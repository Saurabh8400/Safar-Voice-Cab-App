package com.safar.controller;

import com.safar.dto.AdminDtos.*;
import com.safar.dto.RideDtos.CancelRideRequest;
import com.safar.dto.RideDtos.RideResponse;
import com.safar.model.PromoCode;
import com.safar.service.AdminService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
public class AdminController {

    private final AdminService adminService;

    public AdminController(AdminService adminService) {
        this.adminService = adminService;
    }

    @GetMapping("/api/admin/dashboard")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<AdminDashboardResponse> getDashboard() {
        return ResponseEntity.ok(adminService.getDashboard());
    }

    @GetMapping("/api/admin/admins")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<AdminUserView>> getAdmins() {
        return ResponseEntity.ok(adminService.getAllAdmins());
    }

    @PostMapping("/api/admin/admins")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<AdminUserView> createAdmin(@Valid @RequestBody CreateAdminRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(adminService.createAdmin(request));
    }

    @DeleteMapping("/api/admin/admins/{userId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, String>> deleteAdmin(
            @PathVariable Long userId,
            Authentication authentication) {
        adminService.deleteAdmin(userId, authentication.getName());
        return ResponseEntity.ok(Map.of("message", "Admin account removed"));
    }

    @GetMapping("/api/admin/customers")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<CustomerAdminView>> getCustomers() {
        return ResponseEntity.ok(adminService.getAllCustomers());
    }

    @PutMapping("/api/admin/customers/{userId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<CustomerAdminView> updateCustomer(
            @PathVariable Long userId,
            @RequestBody UpdateCustomerRequest request) {
        return ResponseEntity.ok(adminService.updateCustomer(userId, request));
    }

    @PostMapping("/api/admin/customers/{userId}/wallet")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<CustomerAdminView> adjustCustomerWallet(
            @PathVariable Long userId,
            @Valid @RequestBody WalletAdjustRequest request) {
        return ResponseEntity.ok(adminService.adjustCustomerWallet(userId, request));
    }

    @GetMapping("/api/admin/drivers")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<DriverAdminView>> getDrivers() {
        return ResponseEntity.ok(adminService.getAllDrivers());
    }

    @PostMapping("/api/admin/drivers")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<DriverAdminView> createDriver(@Valid @RequestBody CreateDriverRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(adminService.createDriver(request));
    }

    @PutMapping("/api/admin/drivers/{driverId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<DriverAdminView> updateDriver(
            @PathVariable Long driverId,
            @RequestBody UpdateDriverRequest request) {
        return ResponseEntity.ok(adminService.updateDriver(driverId, request));
    }

    @PatchMapping("/api/admin/drivers/{driverId}/online")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<DriverAdminView> toggleDriverOnline(@PathVariable Long driverId) {
        return ResponseEntity.ok(adminService.toggleDriverOnline(driverId));
    }

    @PatchMapping("/api/admin/users/{userId}/status")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, String>> toggleUserStatus(@PathVariable Long userId) {
        adminService.toggleUserActiveStatus(userId);
        return ResponseEntity.ok(Map.of("message", "User status updated"));
    }

    @DeleteMapping("/api/admin/users/{userId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, String>> deleteUser(@PathVariable Long userId) {
        adminService.deleteUser(userId);
        return ResponseEntity.ok(Map.of("message", "User deleted successfully"));
    }

    @PostMapping("/api/admin/rides/{rideId}/assign")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<RideResponse> assignDriver(
            @PathVariable Long rideId,
            @Valid @RequestBody AssignDriverRequest request) {
        return ResponseEntity.ok(adminService.assignDriverToRide(rideId, request.driverId()));
    }

    @PostMapping("/api/admin/rides/{rideId}/cancel")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<RideResponse> cancelRideAsAdmin(
            @PathVariable Long rideId,
            @RequestBody(required = false) CancelRideRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(adminService.cancelRideAsAdmin(
                rideId,
                request != null ? request.reason() : "Cancelled by admin",
                authentication.getName()
        ));
    }

    @GetMapping("/api/admin/promos")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<PromoCode>> getAllPromos() {
        return ResponseEntity.ok(adminService.getAllPromos());
    }

    @PostMapping("/api/admin/promos")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<PromoCode> createPromo(@Valid @RequestBody CreatePromoRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(adminService.createPromo(request));
    }

    @PatchMapping("/api/admin/promos/{promoId}/toggle")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<PromoCode> togglePromo(@PathVariable Long promoId) {
        return ResponseEntity.ok(adminService.togglePromo(promoId));
    }

    @DeleteMapping("/api/admin/promos/{promoId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, String>> deletePromo(@PathVariable Long promoId) {
        adminService.deletePromo(promoId);
        return ResponseEntity.ok(Map.of("message", "Promo code deleted"));
    }

    @GetMapping("/api/promos/active")
    public ResponseEntity<List<PromoCode>> getActivePromos() {
        return ResponseEntity.ok(adminService.getActivePromos());
    }
}
