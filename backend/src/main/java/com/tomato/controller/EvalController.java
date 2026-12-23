package com.tomato.controller;

import com.tomato.dto.EvalActorsRequest;
import com.tomato.dto.EvalActorsResponse;
import com.tomato.service.EvalService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/eval")
@Tag(name = "Evaluation Hooks", description = "AccioJob automated evaluation hooks (requires EVAL_MODE=true)")
public class EvalController
{
    private final EvalService evalService;

    public EvalController(EvalService evalService)
    {
        this.evalService = evalService;
    }

    @PostMapping("/actors")
    @Operation(summary = "Create evaluation riders, restaurants, and customers with JWT tokens")
    public ResponseEntity<EvalActorsResponse> createActors(@Valid @RequestBody EvalActorsRequest request)
    {
        return ResponseEntity.ok(evalService.createActors(request));
    }
}
