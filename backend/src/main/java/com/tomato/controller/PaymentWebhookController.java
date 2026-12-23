package com.tomato.controller;

import com.tomato.dto.PaymentWebhookResponse;
import com.tomato.payment.PaymentWebhookService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/payments")
@Tag(name = "Payments", description = "Signed payment webhook processing")
public class PaymentWebhookController
{
    private final PaymentWebhookService webhookService;

    public PaymentWebhookController(PaymentWebhookService webhookService)
    {
        this.webhookService = webhookService;
    }

    @PostMapping("/webhook")
    @Operation(summary = "Handle HMAC-SHA256 signed payment webhook events")
    public ResponseEntity<PaymentWebhookResponse> handleWebhook(
            @RequestBody byte[] rawBody,
            @RequestHeader(value = "X-Signature", required = false) String signatureHeader)
    {
        return ResponseEntity.ok(webhookService.processWebhook(rawBody, signatureHeader));
    }
}
