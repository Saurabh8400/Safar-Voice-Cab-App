package com.safar.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public class AdminDtos {

    public record CustomerAdminView(
            Long id,
            String fullName,
            String email,
            String phone,
            BigDecimal walletBalance,
            boolean active,
            long totalRides,
            BigDecimal totalSpent,
            Instant createdAt
    ) {}

    public record DriverAdminView(
            Long driverId,
            Long userId,
            String fullName,
            String email,
            String phone,
            String licenseNumber,
            boolean online,
            boolean active,
            double averageRating,
            int totalRides,
            BigDecimal totalEarnings,
            List<String> cabPlates,
            Instant createdAt
    ) {}

    public record AdminUserView(
            Long id,
            String fullName,
            String email,
            String phone,
            boolean active,
            Instant createdAt
    ) {}

    public record AdminDashboardResponse(
            long totalCustomers,
            long totalDrivers,
            long onlineDrivers,
            long totalCabs,
            long availableCabs,
            long activeRides,
            long completedRides,
            long cancelledRides,
            BigDecimal totalRevenue,
            List<CabDtos.CabResponse> cabs,
            List<RideDtos.RideResponse> recentRides,
            List<CustomerAdminView> customers,
            List<DriverAdminView> drivers,
            List<PaymentDtos.PaymentResponse> recentPayments,
            List<AdminUserView> admins
    ) {}

    public record CreateAdminRequest(
            @NotBlank(message = "Full name is required")
            @Pattern(regexp = ValidationPatterns.NAME_REGEX, message = "Enter a valid full name (2-60 letters)")
            String fullName,

            @NotBlank(message = "Email ID is required")
            @Email(message = "Enter a valid email ID")
            @Pattern(regexp = ValidationPatterns.EMAIL_REGEX, message = "Enter a valid email ID")
            String email,

            @NotBlank(message = "Mobile number is required")
            @Pattern(regexp = ValidationPatterns.PHONE_REGEX, message = "Enter a valid 10-digit mobile number")
            String phone,

            @NotBlank(message = "Password is required")
            @Size(min = 6, max = 64, message = "Password must be 6-64 characters")
            String password
    ) {}

    public record CreatePromoRequest(
            @NotBlank(message = "Promo code is required")
            @Pattern(regexp = ValidationPatterns.PROMO_REGEX, message = "Promo code must be 3-20 letters or digits")
            String code,

            @Min(value = 1, message = "Discount must be at least 1%")
            @Max(value = 90, message = "Discount cannot exceed 90%")
            int discountPercent,

            @NotNull(message = "Max discount is required")
            @DecimalMin(value = "10.00", message = "Max discount must be at least ₹10")
            @DecimalMax(value = "5000.00", message = "Max discount cannot exceed ₹5000")
            BigDecimal maxDiscount,

            String description
    ) {}

    public record UpdateCustomerRequest(
            @Pattern(regexp = ValidationPatterns.NAME_REGEX, message = "Enter a valid full name (2-60 letters)")
            String fullName,

            @Pattern(regexp = ValidationPatterns.PHONE_REGEX, message = "Enter a valid 10-digit mobile number")
            String phone,

            Boolean active,
            BigDecimal walletBalance
    ) {}

    public record WalletAdjustRequest(
            @NotNull(message = "Amount is required")
            @DecimalMin(value = "1.00", message = "Amount must be at least ₹1")
            BigDecimal amount,

            @NotBlank(message = "Adjustment type is required")
            String type,

            String reason
    ) {}

    public record CreateDriverRequest(
            @NotBlank(message = "Full name is required")
            @Pattern(regexp = ValidationPatterns.NAME_REGEX, message = "Enter a valid full name (2-60 letters)")
            String fullName,

            @NotBlank(message = "Email ID is required")
            @Email(message = "Enter a valid email ID")
            @Pattern(regexp = ValidationPatterns.EMAIL_REGEX, message = "Enter a valid email ID")
            String email,

            @NotBlank(message = "Mobile number is required")
            @Pattern(regexp = ValidationPatterns.PHONE_REGEX, message = "Enter a valid 10-digit mobile number")
            String phone,

            @NotBlank(message = "Password is required")
            @Size(min = 6, max = 64, message = "Password must be 6-64 characters")
            String password,

            @NotBlank(message = "Driving License (DL) number is required")
            @Pattern(regexp = ValidationPatterns.DL_REGEX, message = "Enter a valid Driving License number (e.g. KA-01-DL-8841 or UP3220200012345)")
            String licenseNumber
    ) {}

    public record UpdateDriverRequest(
            @Pattern(regexp = ValidationPatterns.NAME_REGEX, message = "Enter a valid full name (2-60 letters)")
            String fullName,

            @Pattern(regexp = ValidationPatterns.PHONE_REGEX, message = "Enter a valid 10-digit mobile number")
            String phone,

            @Pattern(regexp = ValidationPatterns.DL_REGEX, message = "Enter a valid Driving License number")
            String licenseNumber,

            Boolean online,
            Boolean active,

            @DecimalMin(value = "1.0", message = "Rating must be between 1.0 and 5.0")
            @DecimalMax(value = "5.0", message = "Rating must be between 1.0 and 5.0")
            Double averageRating
    ) {}

    public record AssignDriverRequest(
            @NotNull Long driverId
    ) {}
}
