package com.safar.controller;

import com.safar.dto.RideDtos.LocationEvent;
import com.safar.dto.RideDtos.LocationUpdateRequest;
import com.safar.service.DriverService;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Controller;

import java.security.Principal;

@Controller
public class TrackingWebSocketController {

    private final DriverService driverService;

    public TrackingWebSocketController(DriverService driverService) {
        this.driverService = driverService;
    }

    @MessageMapping("/driver/location")
    public void handleLocationPing(@Payload LocationUpdateRequest payload, Principal principal) {
        if (principal != null) {
            LocationEvent event = driverService.updateLocation(payload, principal.getName());
            // DriverService already broadcasts to /topic/rides/{rideId}/location and /topic/fleet/location
        }
    }
}
