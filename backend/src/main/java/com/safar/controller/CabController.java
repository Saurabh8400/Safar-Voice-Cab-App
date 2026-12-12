package com.safar.controller;

import com.safar.dto.CabDtos.*;
import com.safar.service.CabService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/cabs")
public class CabController {

    private final CabService cabService;

    public CabController(CabService cabService) {
        this.cabService = cabService;
    }

    @GetMapping
    public ResponseEntity<List<CabResponse>> listAll() {
        return ResponseEntity.ok(cabService.getAllCabs());
    }

    @GetMapping("/nearby")
    public ResponseEntity<List<CabResponse>> getNearby(
            @RequestParam(defaultValue = "12.9716") double lat,
            @RequestParam(defaultValue = "77.5946") double lng,
            @RequestParam(defaultValue = "25.0") double radiusKm) {
        return ResponseEntity.ok(cabService.getNearbyCabs(lat, lng, radiusKm));
    }

    @GetMapping("/my")
    @PreAuthorize("hasRole('DRIVER')")
    public ResponseEntity<List<CabResponse>> getMyCabs(Authentication authentication) {
        return ResponseEntity.ok(cabService.getMyCabs(authentication.getName()));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('DRIVER', 'ADMIN')")
    public ResponseEntity<CabResponse> addCab(
            @Valid @RequestBody CreateCabRequest request,
            Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(cabService.addCab(request, authentication.getName()));
    }

    @PutMapping("/{cabId}")
    @PreAuthorize("hasAnyRole('DRIVER', 'ADMIN')")
    public ResponseEntity<CabResponse> updateCab(
            @PathVariable Long cabId,
            @RequestBody UpdateCabRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(cabService.updateCab(cabId, request, authentication.getName()));
    }

    @DeleteMapping("/{cabId}")
    @PreAuthorize("hasAnyRole('DRIVER', 'ADMIN')")
    public ResponseEntity<Map<String, String>> removeCab(
            @PathVariable Long cabId,
            Authentication authentication) {
        cabService.removeCab(cabId, authentication.getName());
        return ResponseEntity.ok(Map.of("message", "Cab removed successfully"));
    }
}
