package com.safar.dto;

import java.math.BigDecimal;
import java.util.List;

public class DriverDtos {

    public record DriverAvailabilityRequest(
            boolean online,
            Double lat,
            Double lng
    ) {}

    public record DriverDashboardResponse(
            Long driverProfileId,
            String fullName,
            String licenseNumber,
            boolean online,
            double currentLat,
            double currentLng,
            double averageRating,
            int totalRides,
            BigDecimal totalEarnings,
            List<CabDtos.CabResponse> assignedCabs,
            RideDtos.RideResponse activeRide,
            List<RideDtos.RideResponse> openRequests,
            List<RideDtos.RideResponse> recentRides
    ) {}
}
