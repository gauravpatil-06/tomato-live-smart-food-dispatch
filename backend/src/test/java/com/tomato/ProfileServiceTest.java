package com.tomato;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;

import javax.imageio.ImageIO;

import com.tomato.config.AppProperties;
import com.tomato.dto.ProfileResponse;
import com.tomato.dto.UpdateProfileRequest;
import com.tomato.entity.User;
import com.tomato.enums.UserRole;
import com.tomato.exception.ApiException;
import com.tomato.repository.UserRepository;
import com.tomato.security.AuthenticatedUser;
import com.tomato.service.AvatarImageProcessor;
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
    // Genuine valid 40x40 lossy WebP image generated via Pillow
    private static final byte[] VALID_WEBP_BYTES = Base64.getDecoder().decode(
            "UklGRkoAAABXRUJQVlA4ID4AAABwAwCdASooACgAPm02mEkkIqKhI4gAgA2JZwB2AAA+ekB2WgAA/ueL//8W0joUyH//7aH/60P/1of8uAAAAA=="
    );

    @Mock
    private UserRepository userRepository;
    @Mock
    private MongoTemplate mongoTemplate;
    @Mock
    private AvatarStorageService avatarStorageService;

    private AppProperties appProperties;
    private AvatarImageProcessor imageProcessor;
    private ProfileService profileService;

    @BeforeEach
    void setUp()
    {
        appProperties = new AppProperties();
        imageProcessor = new AvatarImageProcessor(appProperties);
        profileService = new ProfileService(userRepository, mongoTemplate, imageProcessor, avatarStorageService);
    }

    @Test
    void processorResizesLargeJpegPreservingAspectRatio() throws IOException
    {
        byte[] largeJpeg = createSolidImage(1024, 768, "jpg", BufferedImage.TYPE_INT_RGB, Color.ORANGE);
        AvatarImageProcessor.CompressedAvatar result = imageProcessor.validateAndCompress(largeJpeg, "image/jpeg");

        assertEquals("image/jpeg", result.contentType());
        assertEquals(512, result.width());
        assertEquals(384, result.height());
        assertTrue(result.bytes().length > 0);
    }

    @Test
    void processorPreservesTransparencyForPng() throws IOException
    {
        BufferedImage img = new BufferedImage(600, 600, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setColor(new Color(229, 57, 53, 255));
        g.fillOval(50, 50, 500, 500);
        g.dispose();

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ImageIO.write(img, "png", baos);

        AvatarImageProcessor.CompressedAvatar result = imageProcessor.validateAndCompress(baos.toByteArray(), "image/png");
        assertEquals("image/png", result.contentType());
        assertEquals(512, result.width());
        assertEquals(512, result.height());
    }

    @Test
    void processorDecodesAndCompressesValidWebp()
    {
        AvatarImageProcessor.CompressedAvatar result = imageProcessor.validateAndCompress(VALID_WEBP_BYTES, "image/webp");
        assertEquals("image/jpeg", result.contentType());
        assertEquals(40, result.width());
        assertEquals(40, result.height());
        assertTrue(result.bytes().length > 0);
    }

    @Test
    void getProfileReturnsSafeRoleScopedDataWithoutGridFsId()
    {
        User customer = buildUser(39L, "Aditi Gokhale", "aditi@example.in", UserRole.CUSTOMER);
        customer.setPhone("+91 98765 43210");
        customer.setAddress("Koregaon Park, Pune");
        customer.setAvatarGridFsId("677000000000000000000001");
        customer.setAvatarUrl("/api/profile/avatar?v=123456");

        AuthenticatedUser actor = new AuthenticatedUser(39L, "aditi@example.in", UserRole.CUSTOMER);
        when(userRepository.findById(39L)).thenReturn(Optional.of(customer));
        when(mongoTemplate.count(any(Query.class), eq(com.tomato.entity.Order.class))).thenReturn(2L);

        ProfileResponse response = profileService.getProfile(actor);

        assertEquals(39L, response.getId());
        assertEquals("Aditi Gokhale", response.getName());
        assertEquals("aditi@example.in", response.getEmail());
        assertEquals("+91 98765 43210", response.getPhone());
        assertEquals("Koregaon Park, Pune", response.getAddress());
        assertEquals(UserRole.CUSTOMER, response.getRole());
        assertEquals(2L, response.getTotalOrders());
        assertEquals("/api/profile/avatar?v=123456", response.getAvatarUrl());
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
        assertEquals(39L, queryCaptor.getValue().getQueryObject().get("_id"));
        var setDoc = updateCaptor.getValue().getUpdateObject().get("$set", org.bson.Document.class);
        assertNull(setDoc.get("email"));
        assertNull(setDoc.get("role"));
        assertNull(setDoc.get("passwordHash"));
        assertNull(setDoc.get("riderCapacity"));
    }

    @Test
    void uploadAvatarRejectsEmptyUnsupportedSpoofedAndOversizedFiles()
    {
        User user = buildUser(39L, "Aditi", "aditi@example.in", UserRole.CUSTOMER);
        AuthenticatedUser actor = new AuthenticatedUser(39L, "aditi@example.in", UserRole.CUSTOMER);
        when(userRepository.findById(39L)).thenReturn(Optional.of(user));

        MockMultipartFile empty = new MockMultipartFile("file", "a.png", "image/png", new byte[0]);
        assertEquals(HttpStatus.BAD_REQUEST,
                assertThrows(ApiException.class, () -> profileService.uploadAvatar(empty, actor)).getStatus());

        MockMultipartFile svg = new MockMultipartFile("file", "a.svg", "image/svg+xml", "<svg></svg>".getBytes());
        assertEquals(HttpStatus.BAD_REQUEST,
                assertThrows(ApiException.class, () -> profileService.uploadAvatar(svg, actor)).getStatus());

        MockMultipartFile fakePng = new MockMultipartFile("file", "exploit.png", "image/png", "not-an-image".getBytes());
        assertEquals(HttpStatus.BAD_REQUEST,
                assertThrows(ApiException.class, () -> profileService.uploadAvatar(fakePng, actor)).getStatus());

        byte[] big = new byte[(int) (2L * 1024L * 1024L) + 10];
        MockMultipartFile large = new MockMultipartFile("file", "big.png", "image/png", big);
        assertEquals(HttpStatus.BAD_REQUEST,
                assertThrows(ApiException.class, () -> profileService.uploadAvatar(large, actor)).getStatus());

        verify(avatarStorageService, never()).storeAvatar(any(), any(), any(), any());
    }

    @Test
    void uploadAvatarReplacesAndDeletesOldGridFsFileOnlyAfterUserUpdate() throws IOException
    {
        User user = buildUser(39L, "Aditi", "aditi@example.in", UserRole.CUSTOMER);
        user.setAvatarGridFsId("677000000000000000000001");
        AuthenticatedUser actor = new AuthenticatedUser(39L, "aditi@example.in", UserRole.CUSTOMER);
        when(userRepository.findById(39L)).thenReturn(Optional.of(user));

        when(avatarStorageService.storeAvatar(eq(39L), any(), eq("avatar.jpg"), any()))
                .thenReturn("677000000000000000000002");

        User updated = buildUser(39L, "Aditi", "aditi@example.in", UserRole.CUSTOMER);
        updated.setAvatarGridFsId("677000000000000000000002");
        updated.setAvatarUrl("/api/profile/avatar?v=999");
        when(mongoTemplate.findAndModify(
                any(Query.class),
                any(Update.class),
                any(FindAndModifyOptions.class),
                eq(User.class)
        )).thenReturn(updated);

        byte[] jpeg = createSolidImage(800, 600, "jpg", BufferedImage.TYPE_INT_RGB, Color.RED);
        MockMultipartFile file = new MockMultipartFile("file", "avatar.jpg", "image/jpeg", jpeg);
        ProfileResponse resp = profileService.uploadAvatar(file, actor);

        assertEquals("/api/profile/avatar?v=999", resp.getAvatarUrl());
        verify(avatarStorageService).deleteAvatarQuietly("677000000000000000000001");
    }

    @Test
    void uploadAvatarCleansUpNewFileAndPreservesOldAvatarIfDbUpdateFails() throws IOException
    {
        User user = buildUser(39L, "Aditi", "aditi@example.in", UserRole.CUSTOMER);
        user.setAvatarGridFsId("677000000000000000000001");
        AuthenticatedUser actor = new AuthenticatedUser(39L, "aditi@example.in", UserRole.CUSTOMER);
        when(userRepository.findById(39L)).thenReturn(Optional.of(user));

        when(avatarStorageService.storeAvatar(eq(39L), any(), eq("avatar.jpg"), any()))
                .thenReturn("677000000000000000000099");
        when(mongoTemplate.findAndModify(
                any(Query.class),
                any(Update.class),
                any(FindAndModifyOptions.class),
                eq(User.class)
        )).thenThrow(new RuntimeException("Simulated Atlas failure"));

        byte[] jpeg = createSolidImage(300, 300, "jpg", BufferedImage.TYPE_INT_RGB, Color.BLUE);
        MockMultipartFile file = new MockMultipartFile("file", "avatar.jpg", "image/jpeg", jpeg);

        assertThrows(RuntimeException.class, () -> profileService.uploadAvatar(file, actor));
        verify(avatarStorageService).deleteAvatarQuietly("677000000000000000000099");
        verify(avatarStorageService, never()).deleteAvatarQuietly("677000000000000000000001");
    }

    @Test
    void getAvatarStreamsAuthenticatedUsersGridFsBytes()
    {
        User user = buildUser(35L, "Priyanka More", "priyanka.rider@tomatolive.in", UserRole.RIDER);
        user.setAvatarGridFsId("677000000000000000000035");
        AuthenticatedUser actor = new AuthenticatedUser(35L, "priyanka.rider@tomatolive.in", UserRole.RIDER);
        when(userRepository.findById(35L)).thenReturn(Optional.of(user));
        when(avatarStorageService.loadAvatar("677000000000000000000035"))
                .thenReturn(new AvatarStorageService.LoadedAvatar(new byte[] {1, 2, 3}, "image/jpeg", Instant.now()));

        AvatarStorageService.LoadedAvatar loaded = profileService.getAvatar(actor);
        assertEquals("image/jpeg", loaded.contentType());
        assertEquals(3, loaded.bytes().length);
    }

    @Test
    void removeAvatarUnsetsReferenceAndDeletesGridFsFileSafely()
    {
        User user = buildUser(35L, "Priyanka More", "priyanka.rider@tomatolive.in", UserRole.RIDER);
        user.setAvatarUrl("/api/profile/avatar?v=123");
        user.setAvatarGridFsId("677000000000000000000035");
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
        verify(avatarStorageService).deleteAvatarQuietly("677000000000000000000035");
    }

    @Test
    void missingAuthenticationReturns401()
    {
        ApiException ex = assertThrows(ApiException.class, () -> profileService.getProfile(null));
        assertEquals(HttpStatus.UNAUTHORIZED, ex.getStatus());
    }

    private byte[] createSolidImage(int w, int h, String format, int type, Color color) throws IOException
    {
        BufferedImage img = new BufferedImage(w, h, type);
        Graphics2D g = img.createGraphics();
        g.setColor(color);
        g.fillRect(0, 0, w, h);
        g.dispose();
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ImageIO.write(img, format, baos);
        return baos.toByteArray();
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
