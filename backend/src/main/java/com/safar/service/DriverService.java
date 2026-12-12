package com.safar.service;

import com.safar.dto.CabDtos.CabResponse;
import com.safar.dto.DriverDtos.*;
import com.safar.dto.RideDtos.*;
import com.safar.exception.ApiException;
import com.safar.model.Cab;
import com.safar.model.DriverProfile;
import com.safar.model.LocationHistory;
import com.safar.model.Ride;
import com.safar.model.enums.CabStatus;
import com.safar.model.enums.RideStatus;
import com.safar.repository.CabRepository;
import com.safar.repository.DriverProfileRepository;
import com.safar.repository.LocationHistoryRepository;
import com.safar.repository.RideRepository;
import org.springframework.http.HttpStatus;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
public class DriverService {

    private static final List<RideStatus> ACTIVE_STATUSES = List.of(
            RideStatus.DRIVER_ASSIGNED, RideStatus.ARRIVING, RideStatus.IN_PROGRESS
    );

    private final DriverProfileRepository driverProfileRepository;
    private final CabRepository cabRepository;
    private final RideRepository rideRepository;
    private final LocationHistoryRepository locationHistoryRepository;
    private final CabService cabService;
    private final RideService rideService;
    private final GeoService geoService;
    private final SimpMessagingTemplate messagingTemplate;

    public DriverService(
            DriverProfileRepository driverProfileRepository,
            CabRepository cabRepository,
            RideRepository rideRepository,
            LocationHistoryRepository locationHistoryRepository,
            CabService cabService,
            RideService rideService,
            GeoService geoService,
            SimpMessagingTemplate messagingTemplate) {
        this.driverProfileRepository = driverProfileRepository;
        this.cabRepository = cabRepository;
        this.rideRepository = rideRepository;
        this.locationHistoryRepository = locationHistoryRepository;
        this.cabService = cabService;
        this.rideService = rideService;
        this.geoService = geoService;
        this.messagingTemplate = messagingTemplate;
    }

    public DriverDashboardResponse getDashboard(String driverEmail) {
        DriverProfile dp = driverProfileRepository.findByUserEmail(driverEmail)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Driver profile not found"));

        List<CabResponse> assignedCabs = cabRepository.findByDriverId(dp.getId()).stream()
                .map(cabService::toCabResponse)
                .toList();

        List<Ride> driverRides = rideRepository.findByDriverIdOrderByRequestedAtDesc(dp.getId());
        RideResponse activeRide = driverRides.stream()
                .filter(r -> ACTIVE_STATUSES.contains(r.getStatus()))
                .findFirst()
                .map(rideService::toRideResponse)
                .orElse(null);

        List<RideResponse> openRequests = rideService.getOpenRequests();
        List<RideResponse> recentRides = driverRides.stream()
                .limit(10)
                .map(rideService::toRideResponse)
                .toList();

        return new DriverDashboardResponse(
                dp.getId(),
                dp.getUser().getFullName(),
                dp.getLicenseNumber(),
                dp.isOnline(),
                dp.getCurrentLat(),
                dp.getCurrentLng(),
                dp.getAverageRating(),
                dp.getTotalRides(),
                dp.getTotalEarnings(),
                assignedCabs,
                activeRide,
                openRequests,
                recentRides
        );
    }

    @Transactional
    public DriverDashboardResponse updateAvailability(DriverAvailabilityRequest req, String driverEmail) {
        DriverProfile dp = driverProfileRepository.findByUserEmail(driverEmail)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Driver profile not found"));

        dp.setOnline(req.online());
        if (req.lat() != null) dp.setCurrentLat(req.lat());
        if (req.lng() != null) dp.setCurrentLng(req.lng());
        driverProfileRepository.save(dp);

        List<Cab> cabs = cabRepository.findByDriverId(dp.getId());
        for (Cab cab : cabs) {
            if (cab.getStatus() != CabStatus.ON_TRIP && cab.getStatus() != CabStatus.MAINTENANCE) {
                cab.setStatus(req.online() ? CabStatus.AVAILABLE : CabStatus.OFFLINE);
            }
            if (req.lat() != null) cab.setCurrentLat(req.lat());
            if (req.lng() != null) cab.setCurrentLng(req.lng());
            cabRepository.save(cab);
        }

        return getDashboard(driverEmail);
    }

    @Transactional
    public LocationEvent updateLocation(LocationUpdateRequest req, String driverEmail) {
        DriverProfile dp = driverProfileRepository.findByUserEmail(driverEmail)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Driver profile not found"));

        double prevLat = dp.getCurrentLat();
        double prevLng = dp.getCurrentLng();
        double heading = req.heading() != null ? req.heading()
                : geoService.calculateHeadingDegrees(prevLat, prevLng, req.lat(), req.lng());

        dp.setCurrentLat(req.lat());
        dp.setCurrentLng(req.lng());
        driverProfileRepository.save(dp);

        List<Cab> cabs = cabRepository.findByDriverId(dp.getId());
        Long activeCabId = null;
        for (Cab cab : cabs) {
            cab.setCurrentLat(req.lat());
            cab.setCurrentLng(req.lng());
            cabRepository.save(cab);
            if (activeCabId == null || cab.getStatus() == CabStatus.ON_TRIP) {
                activeCabId = cab.getId();
            }
        }

        Long rideId = req.rideId();
        if (rideId == null) {
            rideId = rideRepository.findByDriverIdOrderByRequestedAtDesc(dp.getId()).stream()
                    .filter(r -> ACTIVE_STATUSES.contains(r.getStatus()))
                    .map(Ride::getId)
                    .findFirst()
                    .orElse(null);
        }

        if (rideId != null) {
            LocationHistory history = new LocationHistory();
            history.setRideId(rideId);
            history.setDriverId(dp.getId());
            history.setLat(req.lat());
            history.setLng(req.lng());
            history.setHeading(heading);
            locationHistoryRepository.save(history);
        }

        LocationEvent event = new LocationEvent(
                rideId,
                dp.getId(),
                activeCabId,
                req.lat(),
                req.lng(),
                heading,
                Instant.now().toString()
        );

        if (rideId != null) {
            messagingTemplate.convertAndSend("/topic/rides/" + rideId + "/location", event);
        }
        messagingTemplate.convertAndSend("/topic/fleet/location", event);
        return event;
    }
}
