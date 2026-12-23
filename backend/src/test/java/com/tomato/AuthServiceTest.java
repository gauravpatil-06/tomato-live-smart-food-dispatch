package com.tomato;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.util.Optional;

import com.tomato.config.AppProperties;
import com.tomato.dto.AuthResponse;
import com.tomato.dto.LoginRequest;
import com.tomato.dto.SignupRequest;
import com.tomato.entity.User;
import com.tomato.enums.UserRole;
import com.tomato.exception.ApiException;
import com.tomato.repository.UserRepository;
import com.tomato.security.AuthenticatedUser;
import com.tomato.security.JwtService;
import com.tomato.service.AuthService;
import com.tomato.service.SequenceGeneratorService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest
{
    @Mock
    private UserRepository userRepository;

    @Mock
    private SequenceGeneratorService sequenceGenerator;

    private PasswordEncoder passwordEncoder;
    private JwtService jwtService;
    private AuthService authService;

    @BeforeEach
    void setUp()
    {
        AppProperties props = new AppProperties();
        props.getJwt().setSecret("test-jwt-secret-key-that-is-at-least-32-bytes-long");
        props.getJwt().setExpirationMs(3600000L);

        passwordEncoder = new BCryptPasswordEncoder();
        jwtService = new JwtService(props);
        authService = new AuthService(userRepository, sequenceGenerator, passwordEncoder, jwtService);
    }

    @Test
    void signupCustomerHashesPasswordAndIssuesJwt()
    {
        SignupRequest request = new SignupRequest();
        request.setName("Asha");
        request.setEmail("Asha@Example.com");
        request.setPassword("StrongPass123");
        request.setRole(UserRole.CUSTOMER);

        when(userRepository.existsByEmailIgnoreCase("asha@example.com")).thenReturn(false);
        when(sequenceGenerator.generateSequence("users")).thenReturn(1L);
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        AuthResponse response = authService.signup(request);

        assertNotNull(response.getToken());
        assertEquals(1L, response.getUser().getId());
        assertEquals("asha@example.com", response.getUser().getEmail());
        assertEquals(UserRole.CUSTOMER, response.getUser().getRole());

        AuthenticatedUser parsed = jwtService.parseToken(response.getToken());
        assertEquals(1L, parsed.getId());
        assertEquals(UserRole.CUSTOMER, parsed.getRole());
    }

    @Test
    void signupBlocksAdminRole()
    {
        SignupRequest request = new SignupRequest();
        request.setName("Evil");
        request.setEmail("evil@example.com");
        request.setPassword("StrongPass123");
        request.setRole(UserRole.ADMIN);

        ApiException ex = assertThrows(ApiException.class, () -> authService.signup(request));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatus());
    }

    @Test
    void signupRejectsDuplicateEmail()
    {
        SignupRequest request = new SignupRequest();
        request.setName("Dup");
        request.setEmail("dup@example.com");
        request.setPassword("StrongPass123");
        request.setRole(UserRole.RIDER);

        when(userRepository.existsByEmailIgnoreCase("dup@example.com")).thenReturn(true);

        ApiException ex = assertThrows(ApiException.class, () -> authService.signup(request));
        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
    }

    @Test
    void loginVerifiesBcryptPasswordAndRejectsWrongPassword()
    {
        User user = new User();
        user.setId(7L);
        user.setName("Ravi");
        user.setEmail("ravi@example.com");
        user.setRole(UserRole.RIDER);
        user.setRiderCapacity(3);
        user.setPasswordHash(passwordEncoder.encode("CorrectPass99"));

        assertNotEquals("CorrectPass99", user.getPasswordHash());
        assertFalse(user.getPasswordHash().isBlank());

        when(userRepository.findByEmailIgnoreCase("ravi@example.com")).thenReturn(Optional.of(user));

        LoginRequest goodLogin = new LoginRequest();
        goodLogin.setEmail("ravi@example.com");
        goodLogin.setPassword("CorrectPass99");
        AuthResponse ok = authService.login(goodLogin);
        assertEquals(7L, ok.getUser().getId());
        assertEquals(3, ok.getUser().getRiderCapacity());

        LoginRequest badLogin = new LoginRequest();
        badLogin.setEmail("ravi@example.com");
        badLogin.setPassword("WrongPass");
        ApiException ex = assertThrows(ApiException.class, () -> authService.login(badLogin));
        assertEquals(HttpStatus.UNAUTHORIZED, ex.getStatus());
    }
}
