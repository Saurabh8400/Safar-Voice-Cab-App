package com.safar.controller;

import com.safar.dto.DriverDtos.*;
import com.safar.dto.RideDtos.*;
import com.safar.service.DriverService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/drivers")
@PreAuthorize("hasRole('DRIVER')")
public class DriverController {

    private final DriverService driverService;

    public DriverController(DriverService driverService) {
        this.driverService = driverService;
    }

    @GetMapping("/dashboard")
    public ResponseEntity<DriverDashboardResponse> getDashboard(Authentication authentication) {
        return ResponseEntity.ok(driverService.getDashboard(authentication.getName()));
    }

    @PutMapping("/availability")
    public ResponseEntity<DriverDashboardResponse> updateAvailability(
            @RequestBody DriverAvailabilityRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(driverService.updateAvailability(request, authentication.getName()));
    }

    @PostMapping("/location")
    public ResponseEntity<LocationEvent> updateLocation(
            @Valid @RequestBody LocationUpdateRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(driverService.updateLocation(request, authentication.getName()));
    }
}
