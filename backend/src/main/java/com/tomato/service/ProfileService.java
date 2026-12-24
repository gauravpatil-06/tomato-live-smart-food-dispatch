package com.tomato.service;

import java.io.IOException;
import java.time.Instant;
import java.util.Map;

import com.tomato.config.AppProperties;
import com.tomato.dto.GeoPointDto;
import com.tomato.dto.ProfileResponse;
import com.tomato.dto.UpdateProfileRequest;
import com.tomato.entity.MenuItem;
import com.tomato.entity.Order;
import com.tomato.entity.User;
import com.tomato.enums.UserRole;
import com.tomato.exception.ApiException;
import com.tomato.repository.UserRepository;
import com.tomato.security.AuthenticatedUser;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
public class ProfileService
{
    private static final Map<String, String> ALLOWED_CONTENT_TYPES = Map.of(
            "image/jpeg", "jpg",
            "image/jpg", "jpg",
            "image/png", "png",
            "image/webp", "webp"
    );

    private final UserRepository userRepository;
    private final MongoTemplate mongoTemplate;
    private final AvatarStorageService avatarStorageService;
    private final AppProperties appProperties;

    public ProfileService(UserRepository userRepository,
                          MongoTemplate mongoTemplate,
                          AvatarStorageService avatarStorageService,
                          AppProperties appProperties)
    {
        this.userRepository = userRepository;
        this.mongoTemplate = mongoTemplate;
        this.avatarStorageService = avatarStorageService;
        this.appProperties = appProperties;
    }

    public ProfileResponse getProfile(AuthenticatedUser actor)
    {
        User user = requireAuthenticatedUser(actor);
        return toResponse(user);
    }

    public ProfileResponse updateProfile(UpdateProfileRequest request, AuthenticatedUser actor)
    {
        Long userId = requireUserId(actor);
        String trimmedName = request.getName().trim();
        String normalizedPhone = normalizeOptional(request.getPhone());
        String normalizedAddress = normalizeOptional(request.getAddress());

        Instant now = Instant.now();
        Update update = new Update()
                .set("name", trimmedName)
                .set("updatedAt", now);

        if (normalizedPhone == null)
        {
            update.unset("phone");
        }
        else
        {
            update.set("phone", normalizedPhone);
        }

        if (normalizedAddress == null)
        {
            update.unset("address");
        }
        else
        {
            update.set("address", normalizedAddress);
        }

        // Targeted update strictly scoped to actor's JWT ID; email/role/password/capacity are never touched.
        User updated = mongoTemplate.findAndModify(
                Query.query(Criteria.where("_id").is(userId)),
                update,
                FindAndModifyOptions.options().returnNew(true),
                User.class
        );

        if (updated == null)
        {
            throw new ApiException(HttpStatus.NOT_FOUND, "User profile not found");
        }
        return toResponse(updated);
    }

    public ProfileResponse uploadAvatar(MultipartFile file, AuthenticatedUser actor)
    {
        User user = requireAuthenticatedUser(actor);

        if (file == null || file.isEmpty())
        {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Please select an image file to upload");
        }

        long maxBytes = appProperties.getCloudinary().getMaxAvatarBytes();
        if (file.getSize() > maxBytes)
        {
            long maxMb = Math.max(1, maxBytes / (1024L * 1024L));
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Profile picture must be smaller than " + maxMb + " MB");
        }

        String contentType = file.getContentType() != null
                ? file.getContentType().trim().toLowerCase()
                : "";
        String extension = ALLOWED_CONTENT_TYPES.get(contentType);
        if (extension == null)
        {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Unsupported image format. Allowed formats: JPEG, PNG, WebP");
        }

        byte[] bytes;
        try
        {
            bytes = file.getBytes();
        }
        catch (IOException ex)
        {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Could not read uploaded image file");
        }

        if (!hasValidImageSignature(bytes, extension))
        {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Uploaded file content does not match a valid JPEG, PNG, or WebP image");
        }

        AvatarStorageService.StoredAvatar stored =
                avatarStorageService.uploadAvatar(user.getId(), bytes, contentType, extension);

        String previousPublicId = user.getAvatarPublicId();
        Instant now = Instant.now();

        User updated = mongoTemplate.findAndModify(
                Query.query(Criteria.where("_id").is(user.getId())),
                new Update()
                        .set("avatarUrl", stored.secureUrl())
                        .set("avatarPublicId", stored.publicId())
                        .set("updatedAt", now),
                FindAndModifyOptions.options().returnNew(true),
                User.class
        );

        if (updated == null)
        {
            avatarStorageService.deleteAvatarQuietly(stored.publicId());
            throw new ApiException(HttpStatus.NOT_FOUND, "User profile not found");
        }

        if (previousPublicId != null && !previousPublicId.equals(stored.publicId()))
        {
            avatarStorageService.deleteAvatarQuietly(previousPublicId);
        }

        return toResponse(updated);
    }

    public ProfileResponse removeAvatar(AuthenticatedUser actor)
    {
        User user = requireAuthenticatedUser(actor);
        String previousPublicId = user.getAvatarPublicId();

        User updated = mongoTemplate.findAndModify(
                Query.query(Criteria.where("_id").is(user.getId())),
                new Update()
                        .unset("avatarUrl")
                        .unset("avatarPublicId")
                        .set("updatedAt", Instant.now()),
                FindAndModifyOptions.options().returnNew(true),
                User.class
        );

        if (updated == null)
        {
            throw new ApiException(HttpStatus.NOT_FOUND, "User profile not found");
        }

        if (previousPublicId != null && !previousPublicId.isBlank())
        {
            avatarStorageService.deleteAvatarQuietly(previousPublicId);
        }

        return toResponse(updated);
    }

    private User requireAuthenticatedUser(AuthenticatedUser actor)
    {
        Long userId = requireUserId(actor);
        return userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "User profile not found"));
    }

    private Long requireUserId(AuthenticatedUser actor)
    {
        if (actor == null || actor.getId() == null)
        {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return actor.getId();
    }

    private String normalizeOptional(String value)
    {
        if (value == null)
        {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private boolean hasValidImageSignature(byte[] bytes, String extension)
    {
        if (bytes == null || bytes.length < 12)
        {
            return false;
        }
        return switch (extension)
        {
            case "jpg" -> (bytes[0] & 0xFF) == 0xFF
                    && (bytes[1] & 0xFF) == 0xD8
                    && (bytes[2] & 0xFF) == 0xFF;
            case "png" -> (bytes[0] & 0xFF) == 0x89
                    && (bytes[1] & 0xFF) == 0x50
                    && (bytes[2] & 0xFF) == 0x4E
                    && (bytes[3] & 0xFF) == 0x47
                    && (bytes[4] & 0xFF) == 0x0D
                    && (bytes[5] & 0xFF) == 0x0A
                    && (bytes[6] & 0xFF) == 0x1A
                    && (bytes[7] & 0xFF) == 0x0A;
            case "webp" -> bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
                    && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P';
            default -> false;
        };
    }

    private ProfileResponse toResponse(User user)
    {
        ProfileResponse response = new ProfileResponse();
        response.setId(user.getId());
        response.setName(user.getName());
        response.setEmail(user.getEmail());
        response.setPhone(user.getPhone());
        response.setAddress(user.getAddress());
        response.setAvatarUrl(user.getAvatarUrl());
        response.setRole(user.getRole());
        response.setCreatedAt(user.getCreatedAt());
        response.setUpdatedAt(user.getUpdatedAt());
        response.setAvatarStorageConfigured(avatarStorageService.isConfigured());

        UserRole role = user.getRole();
        if (role == UserRole.RIDER)
        {
            response.setRiderCapacity(user.getRiderCapacity());
            response.setActiveAssignmentsCount(user.getActiveAssignmentsCount());
            long totalDeliveries = mongoTemplate.count(
                    Query.query(Criteria.where("riderId").is(user.getId())),
                    Order.class
            );
            response.setTotalOrders(totalDeliveries);
        }
        else if (role == UserRole.RESTAURANT)
        {
            if (user.getDefaultLocation() != null)
            {
                response.setRestaurantLocation(new GeoPointDto(
                        user.getDefaultLocation().getY(),
                        user.getDefaultLocation().getX()
                ));
            }
            long menuCount = mongoTemplate.count(
                    Query.query(Criteria.where("restaurantId").is(user.getId())),
                    MenuItem.class
            );
            long restaurantOrders = mongoTemplate.count(
                    Query.query(Criteria.where("restaurantId").is(user.getId())),
                    Order.class
            );
            response.setMenuItemCount(menuCount);
            response.setTotalOrders(restaurantOrders);
        }
        else if (role == UserRole.CUSTOMER)
        {
            long customerOrders = mongoTemplate.count(
                    Query.query(Criteria.where("customerId").is(user.getId())),
                    Order.class
            );
            response.setTotalOrders(customerOrders);
        }

        return response;
    }
}
