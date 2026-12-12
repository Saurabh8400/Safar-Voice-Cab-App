package com.safar.controller;

import com.safar.dto.RideDtos.*;
import com.safar.model.LocationHistory;
import com.safar.service.RideService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/rides")
public class RideController {

    private final RideService rideService;

    public RideController(RideService rideService) {
        this.rideService = rideService;
    }

    @PostMapping("/estimate")
    public ResponseEntity<FareEstimateResponse> estimateFare(@Valid @RequestBody FareEstimateRequest request) {
        return ResponseEntity.ok(rideService.estimateFare(request));
    }

    @PostMapping
    @PreAuthorize("hasRole('CUSTOMER')")
    public ResponseEntity<RideResponse> bookRide(
            @Valid @RequestBody BookRideRequest request,
            Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(rideService.bookRide(request, authentication.getName()));
    }

    @GetMapping("/my")
    public ResponseEntity<List<RideResponse>> getMyRides(Authentication authentication) {
        return ResponseEntity.ok(rideService.getMyRides(authentication.getName()));
    }

    @GetMapping("/open")
    @PreAuthorize("hasAnyRole('DRIVER', 'ADMIN')")
    public ResponseEntity<List<RideResponse>> getOpenRequests() {
        return ResponseEntity.ok(rideService.getOpenRequests());
    }

    @GetMapping("/{rideId}")
    public ResponseEntity<RideResponse> getRideById(
            @PathVariable Long rideId,
            Authentication authentication) {
        return ResponseEntity.ok(rideService.getRideById(rideId, authentication.getName()));
    }

    @GetMapping("/{rideId}/locations")
    public ResponseEntity<List<LocationHistory>> getRideLocations(@PathVariable Long rideId) {
        return ResponseEntity.ok(rideService.getRideLocationHistory(rideId));
    }

    @PostMapping("/{rideId}/accept")
    @PreAuthorize("hasRole('DRIVER')")
    public ResponseEntity<RideResponse> acceptRide(
            @PathVariable Long rideId,
            Authentication authentication) {
        return ResponseEntity.ok(rideService.acceptRide(rideId, authentication.getName()));
    }

    @PostMapping("/{rideId}/arriving")
    @PreAuthorize("hasRole('DRIVER')")
    public ResponseEntity<RideResponse> markArriving(
            @PathVariable Long rideId,
            Authentication authentication) {
        return ResponseEntity.ok(rideService.markArriving(rideId, authentication.getName()));
    }

    @PostMapping("/{rideId}/start")
    @PreAuthorize("hasRole('DRIVER')")
    public ResponseEntity<RideResponse> startRide(
            @PathVariable Long rideId,
            @Valid @RequestBody OtpStartRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(rideService.startRide(rideId, request.otp(), authentication.getName()));
    }

    @PostMapping("/{rideId}/complete")
    @PreAuthorize("hasRole('DRIVER')")
    public ResponseEntity<RideResponse> completeRide(
            @PathVariable Long rideId,
            Authentication authentication) {
        return ResponseEntity.ok(rideService.completeRide(rideId, authentication.getName()));
    }

    @PostMapping("/{rideId}/cancel")
    public ResponseEntity<RideResponse> cancelRide(
            @PathVariable Long rideId,
            @RequestBody(required = false) CancelRideRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(rideService.cancelRide(rideId, request, authentication.getName()));
    }

    @PostMapping("/{rideId}/rate")
    @PreAuthorize("hasRole('CUSTOMER')")
    public ResponseEntity<RideResponse> rateRide(
            @PathVariable Long rideId,
            @Valid @RequestBody RatingRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(rideService.rateRide(rideId, request, authentication.getName()));
    }
}
