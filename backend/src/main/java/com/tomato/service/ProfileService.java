package com.tomato.service;

import java.io.IOException;
import java.time.Instant;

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
    private final UserRepository userRepository;
    private final MongoTemplate mongoTemplate;
    private final AvatarImageProcessor imageProcessor;
    private final AvatarStorageService avatarStorageService;

    public ProfileService(UserRepository userRepository,
                          MongoTemplate mongoTemplate,
                          AvatarImageProcessor imageProcessor,
                          AvatarStorageService avatarStorageService)
    {
        this.userRepository = userRepository;
        this.mongoTemplate = mongoTemplate;
        this.imageProcessor = imageProcessor;
        this.avatarStorageService = avatarStorageService;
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

        byte[] rawBytes;
        try
        {
            rawBytes = file.getBytes();
        }
        catch (IOException ex)
        {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Could not read uploaded image file");
        }

        // Validate format, magic bytes, dimensions, strip metadata, and compress BEFORE storing.
        AvatarImageProcessor.CompressedAvatar compressed =
                imageProcessor.validateAndCompress(rawBytes, file.getContentType());

        Instant now = Instant.now();
        String newGridFsId = avatarStorageService.storeAvatar(
                user.getId(),
                compressed,
                file.getOriginalFilename(),
                now
        );

        String previousGridFsId = user.getAvatarGridFsId();
        String avatarEndpoint = "/api/profile/avatar?v=" + now.toEpochMilli();

        User updated;
        try
        {
            updated = mongoTemplate.findAndModify(
                    Query.query(Criteria.where("_id").is(user.getId())),
                    new Update()
                            .set("avatarGridFsId", newGridFsId)
                            .set("avatarUrl", avatarEndpoint)
                            .set("updatedAt", now),
                    FindAndModifyOptions.options().returnNew(true),
                    User.class
            );
        }
        catch (RuntimeException ex)
        {
            // Preserve previous avatar and clean up orphaned GridFS upload on DB failure.
            avatarStorageService.deleteAvatarQuietly(newGridFsId);
            throw ex;
        }

        if (updated == null)
        {
            avatarStorageService.deleteAvatarQuietly(newGridFsId);
            throw new ApiException(HttpStatus.NOT_FOUND, "User profile not found");
        }

        if (previousGridFsId != null && !previousGridFsId.equals(newGridFsId))
        {
            avatarStorageService.deleteAvatarQuietly(previousGridFsId);
        }

        return toResponse(updated);
    }

    public AvatarStorageService.LoadedAvatar getAvatar(AuthenticatedUser actor)
    {
        User user = requireAuthenticatedUser(actor);
        String gridFsId = user.getAvatarGridFsId();
        if (gridFsId == null || gridFsId.isBlank())
        {
            throw new ApiException(HttpStatus.NOT_FOUND, "No profile picture found");
        }

        AvatarStorageService.LoadedAvatar loaded = avatarStorageService.loadAvatar(gridFsId);
        if (loaded == null)
        {
            // Self-heal dangling reference if the GridFS file is missing.
            mongoTemplate.updateFirst(
                    Query.query(Criteria.where("_id").is(user.getId()).and("avatarGridFsId").is(gridFsId)),
                    new Update().unset("avatarGridFsId").unset("avatarUrl"),
                    User.class
            );
            throw new ApiException(HttpStatus.NOT_FOUND, "Profile picture is unavailable");
        }
        return loaded;
    }

    public ProfileResponse removeAvatar(AuthenticatedUser actor)
    {
        User user = requireAuthenticatedUser(actor);
        String previousGridFsId = user.getAvatarGridFsId();

        User updated = mongoTemplate.findAndModify(
                Query.query(Criteria.where("_id").is(user.getId())),
                new Update()
                        .unset("avatarGridFsId")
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

        if (previousGridFsId != null && !previousGridFsId.isBlank())
        {
            avatarStorageService.deleteAvatarQuietly(previousGridFsId);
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
