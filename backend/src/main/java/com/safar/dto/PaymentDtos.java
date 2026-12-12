package com.safar.dto;

import com.safar.model.enums.PaymentMethod;
import com.safar.model.enums.PaymentStatus;
import com.safar.model.enums.WalletTxType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public class PaymentDtos {

    public record CreateOrderRequest(
            Long rideId,
            @NotNull PaymentMethod method,
            @DecimalMin("1.00") BigDecimal amount,
            String purpose
    ) {}

    public record VerifyPaymentRequest(
            @NotBlank String gatewayOrderId,
            String upiId,
            String cardLast4,
            boolean simulateFailure
    ) {}

    public record WalletTopupRequest(
            @NotNull @DecimalMin("10.00") BigDecimal amount,
            @NotNull PaymentMethod method,
            String upiId,
            String cardLast4
    ) {}

    public record PaymentResponse(
            Long id,
            Long rideId,
            Long userId,
            BigDecimal amount,
            PaymentMethod method,
            PaymentStatus status,
            String gatewayOrderId,
            String gatewayPaymentId,
            String gatewaySignature,
            String purpose,
            String failureReason,
            Instant createdAt
    ) {}

    public record WalletTransactionResponse(
            Long id,
            BigDecimal amount,
            WalletTxType type,
            String description,
            String referenceId,
            Instant createdAt
    ) {}

    public record WalletResponse(
            BigDecimal balance,
            List<WalletTransactionResponse> transactions
    ) {}
}
