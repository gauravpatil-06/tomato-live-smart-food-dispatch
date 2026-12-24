package com.tomato.controller;

import com.tomato.dto.ProfileResponse;
import com.tomato.dto.UpdateProfileRequest;
import com.tomato.security.AuthenticatedUser;
import com.tomato.service.ProfileService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/profile")
@Tag(name = "Profile", description = "Authenticated user profile and avatar management")
public class ProfileController
{
    private final ProfileService profileService;

    public ProfileController(ProfileService profileService)
    {
        this.profileService = profileService;
    }

    @GetMapping
    @Operation(summary = "Get the currently authenticated user's profile")
    public ResponseEntity<ProfileResponse> getProfile(@AuthenticationPrincipal AuthenticatedUser actor)
    {
        return ResponseEntity.ok(profileService.getProfile(actor));
    }

    @PutMapping
    @Operation(summary = "Update permitted profile fields (name, phone, address) for the authenticated user")
    public ResponseEntity<ProfileResponse> updateProfile(
            @Valid @RequestBody UpdateProfileRequest request,
            @AuthenticationPrincipal AuthenticatedUser actor)
    {
        return ResponseEntity.ok(profileService.updateProfile(request, actor));
    }

    @PostMapping(value = "/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Upload or replace the authenticated user's profile picture")
    public ResponseEntity<ProfileResponse> uploadAvatar(
            @RequestParam("file") MultipartFile file,
            @AuthenticationPrincipal AuthenticatedUser actor)
    {
        return ResponseEntity.ok(profileService.uploadAvatar(file, actor));
    }

    @DeleteMapping("/avatar")
    @Operation(summary = "Remove the authenticated user's profile picture")
    public ResponseEntity<ProfileResponse> removeAvatar(@AuthenticationPrincipal AuthenticatedUser actor)
    {
        return ResponseEntity.ok(profileService.removeAvatar(actor));
    }
}
