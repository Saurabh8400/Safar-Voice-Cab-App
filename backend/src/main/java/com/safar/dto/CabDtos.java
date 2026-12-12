package com.safar.dto;

import com.safar.model.enums.CabCategory;
import com.safar.model.enums.CabStatus;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public class CabDtos {

    public record CreateCabRequest(
            @NotBlank(message = "Car plate number is required")
            @Pattern(regexp = ValidationPatterns.PLATE_REGEX, message = "Enter a valid car plate number (e.g. KA-01-AB-1234 or UP32AB1234)")
            String plateNumber,

            @NotBlank(message = "Car make is required")
            @Size(min = 2, max = 50, message = "Car make must be 2-50 characters")
            String make,

            @NotBlank(message = "Car model is required")
            @Size(min = 1, max = 50, message = "Car model must be 1-50 characters")
            String model,

            @NotBlank(message = "Car color is required")
            @Pattern(regexp = "^[A-Za-z ]{2,30}$", message = "Enter a valid car color (letters only)")
            String color,

            @NotNull(message = "Category is required")
            CabCategory category,

            @Min(value = 1, message = "Capacity must be at least 1")
            @Max(value = 8, message = "Capacity cannot exceed 8 seats")
            Integer capacity,

            Double currentLat,
            Double currentLng,
            Long driverId
    ) {}

    public record UpdateCabRequest(
            String make,
            String model,
            String color,
            CabCategory category,
            Integer capacity,
            CabStatus status,
            Double currentLat,
            Double currentLng,
            Long driverId
    ) {}

    public record CabResponse(
            Long id,
            String plateNumber,
            String make,
            String model,
            String color,
            CabCategory category,
            int capacity,
            CabStatus status,
            double currentLat,
            double currentLng,
            Long driverId,
            String driverName,
            String driverPhone,
            Double driverRating,
            Boolean driverOnline,
            double baseFare,
            double perKmRate
    ) {}
}
