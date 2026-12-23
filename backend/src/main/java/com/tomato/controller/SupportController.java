package com.tomato.controller;

import com.tomato.dto.SupportAskRequest;
import com.tomato.dto.SupportAskResponse;
import com.tomato.security.AuthenticatedUser;
import com.tomato.service.SupportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/support")
@Tag(name = "Support", description = "AI-powered customer support grounded in real MongoDB state")
public class SupportController
{
    private final SupportService supportService;

    public SupportController(SupportService supportService)
    {
        this.supportService = supportService;
    }

    @PostMapping("/ask")
    @Operation(summary = "Ask a question about an order using real DB state and optional Groq LLM")
    public ResponseEntity<SupportAskResponse> ask(@Valid @RequestBody SupportAskRequest request,
                                                  @AuthenticationPrincipal AuthenticatedUser user)
    {
        return ResponseEntity.ok(supportService.ask(request, user));
    }
}
