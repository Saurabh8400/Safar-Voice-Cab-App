package com.safar.controller;

import com.safar.dto.PaymentDtos.*;
import com.safar.service.PaymentService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/payments")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping("/orders")
    public ResponseEntity<PaymentResponse> createOrder(
            @Valid @RequestBody CreateOrderRequest request,
            Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(paymentService.createOrder(request, authentication.getName()));
    }

    @PostMapping("/verify")
    public ResponseEntity<PaymentResponse> verifyPayment(
            @Valid @RequestBody VerifyPaymentRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(paymentService.verifyAndCapture(request, authentication.getName()));
    }

    @PostMapping("/wallet/topup")
    public ResponseEntity<WalletResponse> topUpWallet(
            @Valid @RequestBody WalletTopupRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(paymentService.topUpWallet(request, authentication.getName()));
    }

    @GetMapping("/wallet")
    public ResponseEntity<WalletResponse> getWallet(Authentication authentication) {
        return ResponseEntity.ok(paymentService.getWallet(authentication.getName()));
    }

    @GetMapping("/history")
    public ResponseEntity<List<PaymentResponse>> getHistory(Authentication authentication) {
        return ResponseEntity.ok(paymentService.getPaymentHistory(authentication.getName()));
    }
}
