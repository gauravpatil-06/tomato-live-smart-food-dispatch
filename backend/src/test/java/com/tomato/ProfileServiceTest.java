package com.tomato;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Optional;

import com.tomato.config.AppProperties;
import com.tomato.dto.ProfileResponse;
import com.tomato.dto.UpdateProfileRequest;
import com.tomato.entity.User;
import com.tomato.enums.UserRole;
import com.tomato.exception.ApiException;
import com.tomato.repository.UserRepository;
import com.tomato.security.AuthenticatedUser;
import com.tomato.service.AvatarStorageService;
import com.tomato.service.ProfileService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;

@ExtendWith(MockitoExtension.class)
class ProfileServiceTest
{
    @Mock
    private UserRepository userRepository;
    @Mock
    private MongoTemplate mongoTemplate;
    @Mock
    private AvatarStorageService avatarStorageService;

    private AppProperties appProperties;
    private ProfileService profileService;

    private static final byte[] VALID_PNG_BYTES = new byte[] {
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52
    };

    @BeforeEach
    void setUp()
    {
        appProperties = new AppProperties();
        profileService = new ProfileService(userRepository, mongoTemplate, avatarStorageService, appProperties);
    }

    @Test
    void getProfileReturnsSafeRoleScopedData()
    {
        User customer = buildUser(39L, "Aditi Gokhale", "aditi@example.in", UserRole.CUSTOMER);
        customer.setPhone("+91 98765 43210");
        customer.setAddress("Koregaon Park, Pune");
        customer.setAvatarPublicId("tomato_live/avatars/secret_id");
        customer.setAvatarUrl("https://res.cloudinary.com/demo/image/upload/v1/avatar.png");

        AuthenticatedUser actor = new AuthenticatedUser(39L, "aditi@example.in", UserRole.CUSTOMER);
        when(userRepository.findById(39L)).thenReturn(Optional.of(customer));
        when(mongoTemplate.count(any(Query.class), eq(com.tomato.entity.Order.class))).thenReturn(2L);
        when(avatarStorageService.isConfigured()).thenReturn(true);

        ProfileResponse response = profileService.getProfile(actor);

        assertEquals(39L, response.getId());
        assertEquals("Aditi Gokhale", response.getName());
        assertEquals("aditi@example.in", response.getEmail());
        assertEquals("+91 98765 43210", response.getPhone());
        assertEquals("Koregaon Park, Pune", response.getAddress());
        assertEquals(UserRole.CUSTOMER, response.getRole());
        assertEquals(2L, response.getTotalOrders());
        assertEquals("https://res.cloudinary.com/demo/image/upload/v1/avatar.png", response.getAvatarUrl());
    }

    @Test
    void updateProfileUpdatesOnlyPermittedFieldsForAuthenticatedUser()
    {
        AuthenticatedUser actor = new AuthenticatedUser(39L, "aditi@example.in", UserRole.CUSTOMER);
        UpdateProfileRequest request = new UpdateProfileRequest();
        request.setName("  Aditi Kulkarni  ");
        request.setPhone(" +91 90000 11111 ");
        request.setAddress(" Baner, Pune ");

        User updated = buildUser(39L, "Aditi Kulkarni", "aditi@example.in", UserRole.CUSTOMER);
        updated.setPhone("+91 90000 11111");
        updated.setAddress("Baner, Pune");

        ArgumentCaptor<Query> queryCaptor = ArgumentCaptor.forClass(Query.class);
        ArgumentCaptor<Update> updateCaptor = ArgumentCaptor.forClass(Update.class);
        when(mongoTemplate.findAndModify(
                queryCaptor.capture(),
                updateCaptor.capture(),
                any(FindAndModifyOptions.class),
                eq(User.class)
        )).thenReturn(updated);

        ProfileResponse response = profileService.updateProfile(request, actor);

        assertEquals("Aditi Kulkarni", response.getName());
        assertEquals("+91 90000 11111", response.getPhone());
        assertEquals("Baner, Pune", response.getAddress());
        assertEquals(39L, queryCaptor.getValue().getQueryObject().get("_id"));
        var setDoc = updateCaptor.getValue().getUpdateObject().get("$set", org.bson.Document.class);
        assertNull(setDoc.get("email"));
        assertNull(setDoc.get("role"));
        assertNull(setDoc.get("passwordHash"));
        assertNull(setDoc.get("riderCapacity"));
    }

    @Test
    void uploadAvatarRejectsEmptyFile()
    {
        User user = buildUser(39L, "Aditi", "aditi@example.in", UserRole.CUSTOMER);
        AuthenticatedUser actor = new AuthenticatedUser(39L, "aditi@example.in", UserRole.CUSTOMER);
        when(userRepository.findById(39L)).thenReturn(Optional.of(user));

        MockMultipartFile empty = new MockMultipartFile("file", "a.png", "image/png", new byte[0]);
        ApiException ex = assertThrows(ApiException.class, () -> profileService.uploadAvatar(empty, actor));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        verify(avatarStorageService, never()).uploadAvatar(any(), any(), any(), any());
    }

    @Test
    void uploadAvatarRejectsSpoofedMimeTypeWithInvalidMagicBytes()
    {
        User user = buildUser(39L, "Aditi", "aditi@example.in", UserRole.CUSTOMER);
        AuthenticatedUser actor = new AuthenticatedUser(39L, "aditi@example.in", UserRole.CUSTOMER);
        when(userRepository.findById(39L)).thenReturn(Optional.of(user));

        MockMultipartFile fakePng = new MockMultipartFile(
                "file",
                "exploit.png",
                "image/png",
                "not-really-an-image-script-payload".getBytes()
        );
        ApiException ex = assertThrows(ApiException.class, () -> profileService.uploadAvatar(fakePng, actor));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        verify(avatarStorageService, never()).uploadAvatar(any(), any(), any(), any());
    }

    @Test
    void uploadAvatarRejectsOversizedFile()
    {
        User user = buildUser(39L, "Aditi", "aditi@example.in", UserRole.CUSTOMER);
        AuthenticatedUser actor = new AuthenticatedUser(39L, "aditi@example.in", UserRole.CUSTOMER);
        when(userRepository.findById(39L)).thenReturn(Optional.of(user));

        byte[] big = new byte[(int) (2L * 1024L * 1024L) + 10];
        MockMultipartFile large = new MockMultipartFile("file", "big.png", "image/png", big);
        ApiException ex = assertThrows(ApiException.class, () -> profileService.uploadAvatar(large, actor));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
    }

    @Test
    void uploadAvatarStoresHttpsUrlAndDeletesPreviousAsset()
    {
        User user = buildUser(39L, "Aditi", "aditi@example.in", UserRole.CUSTOMER);
        user.setAvatarPublicId("tomato_live/avatars/old_1");
        AuthenticatedUser actor = new AuthenticatedUser(39L, "aditi@example.in", UserRole.CUSTOMER);
        when(userRepository.findById(39L)).thenReturn(Optional.of(user));

        when(avatarStorageService.uploadAvatar(eq(39L), any(), eq("image/png"), eq("png")))
                .thenReturn(new AvatarStorageService.StoredAvatar(
                        "https://res.cloudinary.com/demo/image/upload/new.png",
                        "tomato_live/avatars/new_2"
                ));

        User updated = buildUser(39L, "Aditi", "aditi@example.in", UserRole.CUSTOMER);
        updated.setAvatarUrl("https://res.cloudinary.com/demo/image/upload/new.png");
        updated.setAvatarPublicId("tomato_live/avatars/new_2");
        when(mongoTemplate.findAndModify(
                any(Query.class),
                any(Update.class),
                any(FindAndModifyOptions.class),
                eq(User.class)
        )).thenReturn(updated);

        MockMultipartFile png = new MockMultipartFile("file", "avatar.png", "image/png", VALID_PNG_BYTES);
        ProfileResponse resp = profileService.uploadAvatar(png, actor);

        assertEquals("https://res.cloudinary.com/demo/image/upload/new.png", resp.getAvatarUrl());
        verify(avatarStorageService).deleteAvatarQuietly("tomato_live/avatars/old_1");
    }

    @Test
    void removeAvatarUnsetsFieldsAndCleansCloudAsset()
    {
        User user = buildUser(35L, "Priyanka More", "priyanka.rider@tomatolive.in", UserRole.RIDER);
        user.setAvatarUrl("https://res.cloudinary.com/demo/image/upload/r.png");
        user.setAvatarPublicId("tomato_live/avatars/rider_35");
        user.setRiderCapacity(3);
        user.setActiveAssignmentsCount(1);

        AuthenticatedUser actor = new AuthenticatedUser(35L, "priyanka.rider@tomatolive.in", UserRole.RIDER);
        when(userRepository.findById(35L)).thenReturn(Optional.of(user));

        User cleared = buildUser(35L, "Priyanka More", "priyanka.rider@tomatolive.in", UserRole.RIDER);
        cleared.setRiderCapacity(3);
        cleared.setActiveAssignmentsCount(1);
        when(mongoTemplate.findAndModify(
                any(Query.class),
                any(Update.class),
                any(FindAndModifyOptions.class),
                eq(User.class)
        )).thenReturn(cleared);

        ProfileResponse resp = profileService.removeAvatar(actor);

        assertNull(resp.getAvatarUrl());
        assertEquals(3, resp.getRiderCapacity());
        assertEquals(1, resp.getActiveAssignmentsCount());
        verify(avatarStorageService).deleteAvatarQuietly("tomato_live/avatars/rider_35");
    }

    @Test
    void missingAuthenticationReturns401()
    {
        ApiException ex = assertThrows(ApiException.class, () -> profileService.getProfile(null));
        assertEquals(HttpStatus.UNAUTHORIZED, ex.getStatus());
    }

    private User buildUser(Long id, String name, String email, UserRole role)
    {
        User user = new User();
        user.setId(id);
        user.setName(name);
        user.setEmail(email);
        user.setRole(role);
        user.setCreatedAt(Instant.now());
        return user;
    }
}
