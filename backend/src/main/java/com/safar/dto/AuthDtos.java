package com.safar.dto;

import com.safar.model.enums.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public class AuthDtos {

    public record RegisterRequest(
            @NotBlank(message = "Full name is required")
            @Pattern(regexp = ValidationPatterns.NAME_REGEX, message = "Enter a valid full name (2-60 letters)")
            String fullName,

            @NotBlank(message = "Email ID is required")
            @Email(message = "Enter a valid email ID")
            @Pattern(regexp = ValidationPatterns.EMAIL_REGEX, message = "Enter a valid email ID (e.g. name@example.com)")
            String email,

            @NotBlank(message = "Mobile number is required")
            @Pattern(regexp = ValidationPatterns.PHONE_REGEX, message = "Enter a valid 10-digit mobile number (e.g. 9876543210 or +919876543210)")
            String phone,

            @NotBlank(message = "Password is required")
            @Size(min = 6, max = 64, message = "Password must be 6-64 characters")
            String password,

            @NotNull(message = "Role is required")
            Role role,

            String licenseNumber
    ) {}

    public record LoginRequest(
            @NotBlank(message = "Email ID is required")
            @Email(message = "Enter a valid email ID")
            @Pattern(regexp = ValidationPatterns.EMAIL_REGEX, message = "Enter a valid email ID")
            String email,

            @NotBlank(message = "Password is required")
            String password
    ) {}

    public record UserSummary(
            Long id,
            String fullName,
            String email,
            String phone,
            Role role,
            BigDecimal walletBalance,
            String avatarColor,
            Long driverProfileId,
            Boolean online,
            Double averageRating
    ) {}

    public record AuthResponse(
            String token,
            UserSummary user
    ) {}
}
