package com.safar.dto;

import com.safar.model.enums.CabCategory;
import com.safar.model.enums.PaymentMethod;
import com.safar.model.enums.PaymentStatus;
import com.safar.model.enums.RideStatus;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public class RideDtos {

    public record FareEstimateRequest(
            @NotNull double pickupLat,
            @NotNull double pickupLng,
            @NotNull double dropLat,
            @NotNull double dropLng,
            String promoCode
    ) {}

    public record CategoryEstimate(
            CabCategory category,
            String description,
            int capacity,
            double baseFare,
            double perKmRate,
            BigDecimal estimatedFare,
            BigDecimal discountAmount,
            BigDecimal finalFare,
            int etaMinutes,
            int availableCabsCount
    ) {}

    public record FareEstimateResponse(
            double distanceKm,
            int estimatedDurationMin,
            double surgeMultiplier,
            String appliedPromoCode,
            String promoDescription,
            List<CategoryEstimate> categories
    ) {}

    public record BookRideRequest(
            @NotBlank String pickupAddress,
            @NotNull double pickupLat,
            @NotNull double pickupLng,
            @NotBlank String dropAddress,
            @NotNull double dropLat,
            @NotNull double dropLng,
            @NotNull CabCategory cabCategory,
            @NotNull PaymentMethod paymentMethod,
            String promoCode
    ) {}

    public record OtpStartRequest(
            @NotBlank String otp
    ) {}

    public record CancelRideRequest(
            String reason
    ) {}

    public record RatingRequest(
            @Min(1) @Max(5) int rating,
            String feedback
    ) {}

    public record LocationUpdateRequest(
            @NotNull double lat,
            @NotNull double lng,
            Double heading,
            Long rideId
    ) {}

    public record LocationEvent(
            Long rideId,
            Long driverId,
            Long cabId,
            double lat,
            double lng,
            double heading,
            String timestamp
    ) {}

    public record RideResponse(
            Long id,
            Long customerId,
            String customerName,
            String customerPhone,
            Long driverId,
            String driverName,
            String driverPhone,
            Double driverRating,
            Double driverLat,
            Double driverLng,
            Long cabId,
            String cabPlateNumber,
            String cabModel,
            String cabColor,
            CabCategory cabCategory,
            String pickupAddress,
            double pickupLat,
            double pickupLng,
            String dropAddress,
            double dropLat,
            double dropLng,
            double distanceKm,
            int estimatedDurationMin,
            BigDecimal estimatedFare,
            BigDecimal discountAmount,
            BigDecimal finalFare,
            String promoCode,
            String rideOtp,
            RideStatus status,
            PaymentMethod paymentMethod,
            PaymentStatus paymentStatus,
            String cancellationReason,
            Integer rating,
            String feedback,
            Instant requestedAt,
            Instant startedAt,
            Instant completedAt
    ) {}
}
