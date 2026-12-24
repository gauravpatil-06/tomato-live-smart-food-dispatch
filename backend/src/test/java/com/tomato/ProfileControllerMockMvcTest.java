package com.tomato;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;

import com.tomato.config.AppProperties;
import com.tomato.controller.ProfileController;
import com.tomato.dto.ProfileResponse;
import com.tomato.entity.User;
import com.tomato.enums.UserRole;
import com.tomato.exception.GlobalExceptionHandler;
import com.tomato.security.JwtAuthenticationFilter;
import com.tomato.security.JwtService;
import com.tomato.security.SecurityConfig;
import com.tomato.service.AvatarStorageService;
import com.tomato.service.ProfileService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = ProfileController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtService.class, AppProperties.class,
        GlobalExceptionHandler.class})
@TestPropertySource(properties = {
        "app.jwt.secret=mockmvc-test-secret-key-at-least-32-bytes-long",
        "app.jwt.expiration-ms=3600000"
})
class ProfileControllerMockMvcTest
{
    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private ProfileService profileService;

    @Test
    void unauthenticatedProfileAndAvatarRequestsReturn401() throws Exception
    {
        mockMvc.perform(get("/api/profile"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        mockMvc.perform(get("/api/profile/avatar"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void authenticatedAvatarGetReturnsImageHeadersAndBytes() throws Exception
    {
        User user = new User();
        user.setId(39L);
        user.setEmail("aditi@example.in");
        user.setRole(UserRole.CUSTOMER);
        String token = jwtService.generateToken(user);

        byte[] bytes = new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x00};
        when(profileService.getAvatar(any()))
                .thenReturn(new AvatarStorageService.LoadedAvatar(bytes, "image/jpeg", Instant.now()));

        mockMvc.perform(get("/api/profile/avatar")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_JPEG))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(content().bytes(bytes));
    }

    @Test
    void authenticatedProfileGetAndPutWork() throws Exception
    {
        User user = new User();
        user.setId(39L);
        user.setEmail("aditi@example.in");
        user.setRole(UserRole.CUSTOMER);
        String token = jwtService.generateToken(user);

        ProfileResponse resp = new ProfileResponse();
        resp.setId(39L);
        resp.setName("Aditi Gokhale");
        resp.setEmail("aditi@example.in");
        resp.setPhone("+91 98765 43210");
        resp.setAddress("Koregaon Park, Pune");
        resp.setRole(UserRole.CUSTOMER);

        when(profileService.getProfile(any())).thenReturn(resp);
        when(profileService.updateProfile(any(), any())).thenReturn(resp);
        when(profileService.removeAvatar(any())).thenReturn(resp);

        mockMvc.perform(get("/api/profile")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(39))
                .andExpect(jsonPath("$.name").value("Aditi Gokhale"))
                .andExpect(jsonPath("$.email").value("aditi@example.in"));

        mockMvc.perform(put("/api/profile")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Aditi Gokhale\",\"phone\":\"+91 98765 43210\",\"address\":\"Koregaon Park, Pune\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.phone").value("+91 98765 43210"));

        mockMvc.perform(delete("/api/profile/avatar")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(39));
    }

    @Test
    void invalidPhoneAndBlankNameReturn400() throws Exception
    {
        User user = new User();
        user.setId(39L);
        user.setEmail("aditi@example.in");
        user.setRole(UserRole.CUSTOMER);
        String token = jwtService.generateToken(user);

        mockMvc.perform(put("/api/profile")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\",\"phone\":\"abc\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));
    }
}
