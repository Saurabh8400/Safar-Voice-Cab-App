package com.safar.service;

import com.safar.dto.CabDtos.*;
import com.safar.exception.ApiException;
import com.safar.model.Cab;
import com.safar.model.DriverProfile;
import com.safar.model.User;
import com.safar.model.enums.CabStatus;
import com.safar.model.enums.RideStatus;
import com.safar.model.enums.Role;
import com.safar.repository.CabRepository;
import com.safar.repository.DriverProfileRepository;
import com.safar.repository.RideRepository;
import com.safar.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;

@Service
public class CabService {

    private static final List<RideStatus> ACTIVE_RIDE_STATUSES = List.of(
            RideStatus.REQUESTED, RideStatus.DRIVER_ASSIGNED, RideStatus.ARRIVING, RideStatus.IN_PROGRESS
    );

    private final CabRepository cabRepository;
    private final DriverProfileRepository driverProfileRepository;
    private final UserRepository userRepository;
    private final RideRepository rideRepository;
    private final GeoService geoService;

    public CabService(
            CabRepository cabRepository,
            DriverProfileRepository driverProfileRepository,
            UserRepository userRepository,
            RideRepository rideRepository,
            GeoService geoService) {
        this.cabRepository = cabRepository;
        this.driverProfileRepository = driverProfileRepository;
        this.userRepository = userRepository;
        this.rideRepository = rideRepository;
        this.geoService = geoService;
    }

    @Transactional
    public CabResponse addCab(CreateCabRequest req, String actorEmail) {
        String plate = req.plateNumber().trim().toUpperCase();
        if (cabRepository.existsByPlateNumberIgnoreCase(plate)) {
            throw new ApiException(HttpStatus.CONFLICT, "Cab with plate number " + plate + " already exists");
        }

        User actor = userRepository.findByEmail(actorEmail)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "User not found"));

        DriverProfile assignedDriver = null;
        if (req.driverId() != null) {
            assignedDriver = driverProfileRepository.findById(req.driverId())
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Driver profile not found"));
        } else if (actor.getRole() == Role.DRIVER) {
            assignedDriver = driverProfileRepository.findByUserId(actor.getId())
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Driver profile not found"));
            boolean hasActiveCab = cabRepository.findByDriverId(assignedDriver.getId()).stream()
                    .anyMatch(existing -> existing.getStatus() != CabStatus.MAINTENANCE);
            if (hasActiveCab) {
                throw new ApiException(
                        HttpStatus.BAD_REQUEST,
                        "One Active Cab Limit: Your account already has a registered cab. Remove or deactivate your existing vehicle before adding a new one."
                );
            }
        }

        Cab cab = new Cab();
        cab.setPlateNumber(plate);
        cab.setMake(req.make().trim());
        cab.setModel(req.model().trim());
        cab.setColor(req.color().trim());
        cab.setCategory(req.category());
        cab.setCapacity(req.capacity() != null ? req.capacity() : req.category().getDefaultCapacity());
        cab.setStatus(CabStatus.AVAILABLE);
        cab.setDriver(assignedDriver);

        double lat = req.currentLat() != null ? req.currentLat()
                : (assignedDriver != null ? assignedDriver.getCurrentLat() : 12.9716);
        double lng = req.currentLng() != null ? req.currentLng()
                : (assignedDriver != null ? assignedDriver.getCurrentLng() : 77.5946);
        cab.setCurrentLat(lat);
        cab.setCurrentLng(lng);

        return toCabResponse(cabRepository.save(cab));
    }

    @Transactional
    public CabResponse updateCab(Long cabId, UpdateCabRequest req, String actorEmail) {
        Cab cab = cabRepository.findById(cabId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Cab not found"));

        User actor = userRepository.findByEmail(actorEmail)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "User not found"));
        verifyCabManagementAccess(cab, actor);

        if (req.make() != null && !req.make().isBlank()) cab.setMake(req.make().trim());
        if (req.model() != null && !req.model().isBlank()) cab.setModel(req.model().trim());
        if (req.color() != null && !req.color().isBlank()) cab.setColor(req.color().trim());
        if (req.category() != null) cab.setCategory(req.category());
        if (req.capacity() != null && req.capacity() > 0) cab.setCapacity(req.capacity());
        if (req.status() != null) {
            if (actor.getRole() == Role.DRIVER && req.status() != CabStatus.MAINTENANCE && cab.getDriver() != null) {
                boolean anotherActive = cabRepository.findByDriverId(cab.getDriver().getId()).stream()
                        .anyMatch(other -> !other.getId().equals(cab.getId()) && other.getStatus() != CabStatus.MAINTENANCE);
                if (anotherActive) {
                    throw new ApiException(
                            HttpStatus.BAD_REQUEST,
                            "One Active Cab Limit: Your account already has a registered cab. Remove or deactivate your existing vehicle before activating another one."
                    );
                }
            }
            cab.setStatus(req.status());
        }
        if (req.currentLat() != null) cab.setCurrentLat(req.currentLat());
        if (req.currentLng() != null) cab.setCurrentLng(req.currentLng());

        if (req.driverId() != null) {
            DriverProfile dp = driverProfileRepository.findById(req.driverId())
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Driver not found"));
            cab.setDriver(dp);
        }

        return toCabResponse(cabRepository.save(cab));
    }

    @Transactional
    public void removeCab(Long cabId, String actorEmail) {
        Cab cab = cabRepository.findById(cabId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Cab not found"));

        User actor = userRepository.findByEmail(actorEmail)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "User not found"));
        verifyCabManagementAccess(cab, actor);

        if (rideRepository.existsByCabIdAndStatusIn(cabId, ACTIVE_RIDE_STATUSES)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Cannot remove cab while it is assigned to an active ride");
        }

        // Detach from historical rides before deleting to preserve ride history integrity
        rideRepository.findAll().stream()
                .filter(r -> r.getCab() != null && r.getCab().getId().equals(cabId))
                .forEach(r -> {
                    r.setCab(null);
                    rideRepository.save(r);
                });

        cabRepository.delete(cab);
    }

    public List<CabResponse> getAllCabs() {
        return cabRepository.findAll().stream()
                .map(this::toCabResponse)
                .toList();
    }

    public List<CabResponse> getMyCabs(String actorEmail) {
        DriverProfile dp = driverProfileRepository.findByUserEmail(actorEmail)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Driver profile not found"));
        return cabRepository.findByDriverId(dp.getId()).stream()
                .map(this::toCabResponse)
                .toList();
    }

    public List<CabResponse> getNearbyCabs(double lat, double lng, double radiusKm) {
        return cabRepository.findByStatus(CabStatus.AVAILABLE).stream()
                .filter(cab -> geoService.calculateDistanceKm(lat, lng, cab.getCurrentLat(), cab.getCurrentLng()) <= radiusKm)
                .sorted(Comparator.comparingDouble(cab -> geoService.calculateDistanceKm(lat, lng, cab.getCurrentLat(), cab.getCurrentLng())))
                .map(this::toCabResponse)
                .toList();
    }

    private void verifyCabManagementAccess(Cab cab, User actor) {
        if (actor.getRole() == Role.ADMIN) return;
        if (actor.getRole() == Role.DRIVER && cab.getDriver() != null
                && cab.getDriver().getUser().getId().equals(actor.getId())) {
            return;
        }
        throw new ApiException(HttpStatus.FORBIDDEN, "Only admins or the owning driver can manage this cab");
    }

    public CabResponse toCabResponse(Cab cab) {
        DriverProfile dp = cab.getDriver();
        return new CabResponse(
                cab.getId(),
                cab.getPlateNumber(),
                cab.getMake(),
                cab.getModel(),
                cab.getColor(),
                cab.getCategory(),
                cab.getCapacity(),
                cab.getStatus(),
                cab.getCurrentLat(),
                cab.getCurrentLng(),
                dp != null ? dp.getId() : null,
                dp != null ? dp.getUser().getFullName() : null,
                dp != null ? dp.getUser().getPhone() : null,
                dp != null ? dp.getAverageRating() : null,
                dp != null ? dp.isOnline() : null,
                cab.getCategory().getBaseFare(),
                cab.getCategory().getPerKmRate()
        );
    }
}
