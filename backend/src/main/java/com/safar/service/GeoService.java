package com.safar.service;

import com.safar.model.enums.CabCategory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;

@Service
public class GeoService {

    private static final double EARTH_RADIUS_KM = 6371.0;

    /**
     * Haversine distance between two coordinates in kilometers (minimum 0.8 km for city trips).
     */
    public double calculateDistanceKm(double lat1, double lng1, double lat2, double lng2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        double rawKm = EARTH_RADIUS_KM * c;
        double roadFactorKm = rawKm * 1.25; // Approximate road distance over straight-line
        return Math.max(0.8, Math.round(roadFactorKm * 100.0) / 100.0);
    }

    public int estimateDurationMinutes(double distanceKm) {
        // Average urban speed ~ 24 km/h => ~2.5 min/km
        return Math.max(4, (int) Math.ceil(distanceKm * 2.5));
    }

    public BigDecimal calculateFare(CabCategory category, double distanceKm, int durationMin, double surgeMultiplier) {
        double total = (category.getBaseFare()
                + (distanceKm * category.getPerKmRate())
                + (durationMin * category.getPerMinRate())) * surgeMultiplier;
        return BigDecimal.valueOf(total).setScale(2, RoundingMode.HALF_UP);
    }

    public double calculateHeadingDegrees(double lat1, double lng1, double lat2, double lng2) {
        double dLng = Math.toRadians(lng2 - lng1);
        double y = Math.sin(dLng) * Math.cos(Math.toRadians(lat2));
        double x = Math.cos(Math.toRadians(lat1)) * Math.sin(Math.toRadians(lat2))
                - Math.sin(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.cos(dLng);
        double bearing = Math.toDegrees(Math.atan2(y, x));
        return (bearing + 360.0) % 360.0;
    }
}
