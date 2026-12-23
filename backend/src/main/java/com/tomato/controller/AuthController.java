package com.tomato.controller;

import com.tomato.dto.AuthResponse;
import com.tomato.dto.LoginRequest;
import com.tomato.dto.SignupRequest;
import com.tomato.dto.UserSummaryDto;
import com.tomato.security.AuthenticatedUser;
import com.tomato.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@Tag(name = "Authentication", description = "Signup and Login APIs")
public class AuthController
{
    private final AuthService authService;

    public AuthController(AuthService authService)
    {
        this.authService = authService;
    }

    @PostMapping("/signup")
    @Operation(summary = "Register a new CUSTOMER, RESTAURANT, or RIDER user")
    public ResponseEntity<AuthResponse> signup(@Valid @RequestBody SignupRequest request)
    {
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.signup(request));
    }

    @PostMapping("/login")
    @Operation(summary = "Authenticate user and return a JWT token")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request)
    {
        return ResponseEntity.ok(authService.login(request));
    }

    @GetMapping("/me")
    @Operation(summary = "Get the currently authenticated user profile from MongoDB")
    public ResponseEntity<UserSummaryDto> me(@AuthenticationPrincipal AuthenticatedUser actor)
    {
        return ResponseEntity.ok(authService.getCurrentUser(actor.getId()));
    }
}
