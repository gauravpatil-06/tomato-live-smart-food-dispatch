package com.tomato.service;

import java.time.Instant;
import java.util.Locale;

import com.tomato.dto.AuthResponse;
import com.tomato.dto.LoginRequest;
import com.tomato.dto.SignupRequest;
import com.tomato.dto.UserSummaryDto;
import com.tomato.entity.User;
import com.tomato.enums.UserRole;
import com.tomato.exception.ApiException;
import com.tomato.repository.UserRepository;
import com.tomato.security.JwtService;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthService
{
    private static final int DEFAULT_RIDER_CAPACITY = 2;

    private final UserRepository userRepository;
    private final SequenceGeneratorService sequenceGenerator;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthService(UserRepository userRepository,
                       SequenceGeneratorService sequenceGenerator,
                       PasswordEncoder passwordEncoder,
                       JwtService jwtService)
    {
        this.userRepository = userRepository;
        this.sequenceGenerator = sequenceGenerator;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    public AuthResponse signup(SignupRequest request)
    {
        if (request.getRole() == UserRole.ADMIN)
        {
            throw new ApiException(HttpStatus.FORBIDDEN, "Public registration cannot assign ADMIN role");
        }

        String normalizedEmail = request.getEmail().trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail))
        {
            throw new ApiException(HttpStatus.CONFLICT, "An account with this email already exists");
        }

        User user = new User();
        user.setId(sequenceGenerator.generateSequence("users"));
        user.setName(request.getName().trim());
        user.setEmail(normalizedEmail);
        user.setPasswordHash(passwordEncoder.encode(request.getPassword()));
        user.setRole(request.getRole());
        user.setActiveAssignmentsCount(0);
        user.setCreatedAt(Instant.now());

        if (request.getRole() == UserRole.RIDER)
        {
            int capacity = request.getRiderCapacity() != null ? request.getRiderCapacity() : DEFAULT_RIDER_CAPACITY;
            user.setRiderCapacity(capacity);
        }
        else
        {
            user.setRiderCapacity(0);
        }

        User saved;
        try
        {
            saved = userRepository.save(user);
        }
        catch (DuplicateKeyException ex)
        {
            throw new ApiException(HttpStatus.CONFLICT, "An account with this email already exists");
        }

        String token = jwtService.generateToken(saved);
        return new AuthResponse(token, jwtService.getExpirationMs(), toSummary(saved));
    }

    public AuthResponse login(LoginRequest request)
    {
        String normalizedEmail = request.getEmail().trim().toLowerCase(Locale.ROOT);
        User user = userRepository.findByEmailIgnoreCase(normalizedEmail)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Invalid email or password"));

        if (!passwordEncoder.matches(request.getPassword(), user.getPasswordHash()))
        {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Invalid email or password");
        }

        String token = jwtService.generateToken(user);
        return new AuthResponse(token, jwtService.getExpirationMs(), toSummary(user));
    }

    public UserSummaryDto getCurrentUser(Long userId)
    {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "User not found"));
        return toSummary(user);
    }

    private UserSummaryDto toSummary(User user)
    {
        UserSummaryDto dto = new UserSummaryDto(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getRole(),
                user.getRiderCapacity()
        );
        dto.setAvatarUrl(user.getAvatarUrl());
        return dto;
    }
}
