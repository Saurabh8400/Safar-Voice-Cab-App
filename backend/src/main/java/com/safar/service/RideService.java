package com.safar.service;

import com.safar.dto.RideDtos.*;
import com.safar.dto.ValidationPatterns;
import com.safar.exception.ApiException;
import com.safar.model.*;
import com.safar.model.enums.*;
import com.safar.repository.*;
import org.springframework.http.HttpStatus;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Service
public class RideService {

    private static final List<RideStatus> ACTIVE_STATUSES = List.of(
            RideStatus.REQUESTED, RideStatus.DRIVER_ASSIGNED, RideStatus.ARRIVING, RideStatus.IN_PROGRESS
    );
    private static final SecureRandom RANDOM = new SecureRandom();

    private final RideRepository rideRepository;
    private final UserRepository userRepository;
    private final DriverProfileRepository driverProfileRepository;
    private final CabRepository cabRepository;
    private final PromoCodeRepository promoCodeRepository;
    private final LocationHistoryRepository locationHistoryRepository;
    private final GeoService geoService;
    private final PaymentService paymentService;
    private final SimpMessagingTemplate messagingTemplate;

    public RideService(
            RideRepository rideRepository,
            UserRepository userRepository,
            DriverProfileRepository driverProfileRepository,
            CabRepository cabRepository,
            PromoCodeRepository promoCodeRepository,
            LocationHistoryRepository locationHistoryRepository,
            GeoService geoService,
            PaymentService paymentService,
            SimpMessagingTemplate messagingTemplate) {
        this.rideRepository = rideRepository;
        this.userRepository = userRepository;
        this.driverProfileRepository = driverProfileRepository;
        this.cabRepository = cabRepository;
        this.promoCodeRepository = promoCodeRepository;
        this.locationHistoryRepository = locationHistoryRepository;
        this.geoService = geoService;
        this.paymentService = paymentService;
        this.messagingTemplate = messagingTemplate;
    }

    public FareEstimateResponse estimateFare(FareEstimateRequest req) {
        double distanceKm = geoService.calculateDistanceKm(req.pickupLat(), req.pickupLng(), req.dropLat(), req.dropLng());
        if (distanceKm < 0.05) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Pickup and drop-off locations cannot be the same");
        }
        int durationMin = geoService.estimateDurationMinutes(distanceKm);
        double surge = computeSurgeMultiplier();

        PromoCode promo = resolvePromo(req.promoCode());
        List<Cab> availableCabs = cabRepository.findByStatus(CabStatus.AVAILABLE);

        List<CategoryEstimate> categories = new ArrayList<>();
        for (CabCategory cat : CabCategory.values()) {
            BigDecimal estFare = geoService.calculateFare(cat, distanceKm, durationMin, surge);
            BigDecimal discount = computeDiscount(estFare, promo);
            BigDecimal finalFare = estFare.subtract(discount).max(BigDecimal.valueOf(25.00));

            List<Cab> matching = availableCabs.stream()
                    .filter(c -> c.getCategory() == cat)
                    .toList();

            int eta = matching.stream()
                    .mapToInt(c -> {
                        double d = geoService.calculateDistanceKm(req.pickupLat(), req.pickupLng(), c.getCurrentLat(), c.getCurrentLng());
                        return Math.max(2, (int) Math.ceil(d * 2.2));
                    })
                    .min()
                    .orElse(6);

            categories.add(new CategoryEstimate(
                    cat,
                    cat.getDescription(),
                    cat.getDefaultCapacity(),
                    cat.getBaseFare(),
                    cat.getPerKmRate(),
                    estFare,
                    discount,
                    finalFare,
                    eta,
                    matching.size()
            ));
        }

        return new FareEstimateResponse(
                distanceKm,
                durationMin,
                surge,
                promo != null ? promo.getCode() : null,
                promo != null ? promo.getDescription() : null,
                categories
        );
    }

    @Transactional
    public RideResponse bookRide(BookRideRequest req, String customerEmail) {
        User customer = userRepository.findByEmail(customerEmail)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Customer not found"));

        boolean hasActiveRide = rideRepository.findByCustomerIdOrderByRequestedAtDesc(customer.getId())
                .stream()
                .anyMatch(r -> ACTIVE_STATUSES.contains(r.getStatus()));
        if (hasActiveRide) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "You already have an active ride in progress");
        }

        double distanceKm = geoService.calculateDistanceKm(req.pickupLat(), req.pickupLng(), req.dropLat(), req.dropLng());
        if (distanceKm < 0.05) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Pickup and drop-off locations cannot be the same");
        }
        int durationMin = geoService.estimateDurationMinutes(distanceKm);
        double surge = computeSurgeMultiplier();
        PromoCode promo = resolvePromo(req.promoCode());

        BigDecimal estimatedFare = geoService.calculateFare(req.cabCategory(), distanceKm, durationMin, surge);
        BigDecimal discount = computeDiscount(estimatedFare, promo);
        BigDecimal finalFare = estimatedFare.subtract(discount).max(BigDecimal.valueOf(25.00));

        Ride ride = new Ride();
        ride.setCustomer(customer);
        ride.setCabCategory(req.cabCategory());
        ride.setPickupAddress(req.pickupAddress().trim());
        ride.setPickupLat(req.pickupLat());
        ride.setPickupLng(req.pickupLng());
        ride.setDropAddress(req.dropAddress().trim());
        ride.setDropLat(req.dropLat());
        ride.setDropLng(req.dropLng());
        ride.setDistanceKm(distanceKm);
        ride.setEstimatedDurationMin(durationMin);
        ride.setEstimatedFare(estimatedFare);
        ride.setDiscountAmount(discount);
        ride.setFinalFare(finalFare);
        ride.setPromoCode(promo != null ? promo.getCode() : null);
        ride.setRideOtp(String.format("%04d", RANDOM.nextInt(10000)));
        ride.setPaymentMethod(req.paymentMethod());
        ride.setPaymentStatus(PaymentStatus.PENDING);
        ride.setStatus(RideStatus.REQUESTED);

        Ride saved = rideRepository.save(ride);

        if (req.paymentMethod() == PaymentMethod.WALLET) {
            paymentService.processRideWalletPayment(saved);
            saved = rideRepository.save(saved);
        }

        // Attempt automatic nearest-driver dispatch
        Cab matchedCab = findNearestAvailableCab(req.cabCategory(), req.pickupLat(), req.pickupLng());
        if (matchedCab != null && matchedCab.getDriver() != null) {
            assignCabAndDriver(saved, matchedCab);
            saved = rideRepository.save(saved);
        }

        RideResponse response = toRideResponse(saved);
        broadcastRideUpdate(response);
        return response;
    }

    @Transactional
    public RideResponse acceptRide(Long rideId, String driverEmail) {
        DriverProfile driver = driverProfileRepository.findByUserEmail(driverEmail)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Driver profile not found"));

        if (!driver.isOnline()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Go online before accepting ride requests");
        }

        boolean driverBusy = rideRepository.findByDriverIdOrderByRequestedAtDesc(driver.getId())
                .stream()
                .anyMatch(r -> ACTIVE_STATUSES.contains(r.getStatus()));
        if (driverBusy) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Complete or cancel your current active ride first");
        }

        Ride ride = rideRepository.findById(rideId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Ride not found"));
        if (ride.getStatus() != RideStatus.REQUESTED) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Ride is no longer open for acceptance");
        }

        List<Cab> driverCabs = cabRepository.findByDriverId(driver.getId()).stream()
                .filter(c -> c.getStatus() == CabStatus.AVAILABLE)
                .toList();
        if (driverCabs.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "You do not have an available cab assigned. Add or enable a cab first.");
        }

        Cab chosen = driverCabs.stream()
                .filter(c -> c.getCategory() == ride.getCabCategory())
                .findFirst()
                .orElse(driverCabs.get(0));

        assignCabAndDriver(ride, chosen);
        RideResponse response = toRideResponse(rideRepository.save(ride));
        broadcastRideUpdate(response);
        return response;
    }

    @Transactional
    public RideResponse markArriving(Long rideId, String driverEmail) {
        Ride ride = getDriverOwnedRide(rideId, driverEmail);
        if (ride.getStatus() != RideStatus.DRIVER_ASSIGNED) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Ride must be in DRIVER_ASSIGNED state to mark arriving");
        }
        ride.setStatus(RideStatus.ARRIVING);
        RideResponse response = toRideResponse(rideRepository.save(ride));
        broadcastRideUpdate(response);
        return response;
    }

    @Transactional
    public RideResponse startRide(Long rideId, String otp, String driverEmail) {
        Ride ride = getDriverOwnedRide(rideId, driverEmail);
        if (ride.getStatus() != RideStatus.DRIVER_ASSIGNED && ride.getStatus() != RideStatus.ARRIVING) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Ride cannot be started from status " + ride.getStatus());
        }
        if (otp == null || !otp.trim().matches(ValidationPatterns.OTP_REGEX)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Enter a valid 4-digit trip PIN");
        }
        if (!ride.getRideOtp().equals(otp.trim())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid Ride PIN. Ask customer for the 4-digit PIN.");
        }

        ride.setStatus(RideStatus.IN_PROGRESS);
        ride.setStartedAt(Instant.now());
        RideResponse response = toRideResponse(rideRepository.save(ride));
        broadcastRideUpdate(response);
        return response;
    }

    @Transactional
    public RideResponse completeRide(Long rideId, String driverEmail) {
        Ride ride = getDriverOwnedRide(rideId, driverEmail);
        if (ride.getStatus() != RideStatus.IN_PROGRESS) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Ride must be IN_PROGRESS before completion");
        }

        ride.setStatus(RideStatus.COMPLETED);
        ride.setCompletedAt(Instant.now());

        if (ride.getPaymentStatus() != PaymentStatus.SUCCESS && ride.getPaymentMethod() == PaymentMethod.CASH) {
            paymentService.recordCashPaymentOnCompletion(ride);
        }

        DriverProfile driver = ride.getDriver();
        if (driver != null) {
            driver.setCurrentLat(ride.getDropLat());
            driver.setCurrentLng(ride.getDropLng());
            driver.setTotalRides(driver.getTotalRides() + 1);
            BigDecimal driverShare = ride.getFinalFare().multiply(new BigDecimal("0.85")).setScale(2, RoundingMode.HALF_UP);
            driver.setTotalEarnings(driver.getTotalEarnings().add(driverShare));
            driverProfileRepository.save(driver);
        }

        Cab cab = ride.getCab();
        if (cab != null) {
            cab.setCurrentLat(ride.getDropLat());
            cab.setCurrentLng(ride.getDropLng());
            cab.setStatus(CabStatus.AVAILABLE);
            cabRepository.save(cab);
        }

        RideResponse response = toRideResponse(rideRepository.save(ride));
        broadcastRideUpdate(response);
        return response;
    }

    @Transactional
    public RideResponse cancelRide(Long rideId, CancelRideRequest req, String actorEmail) {
        User actor = userRepository.findByEmail(actorEmail)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "User not found"));
        Ride ride = rideRepository.findById(rideId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Ride not found"));

        boolean isCustomer = ride.getCustomer().getId().equals(actor.getId());
        boolean isDriver = ride.getDriver() != null && ride.getDriver().getUser().getId().equals(actor.getId());
        boolean isAdmin = actor.getRole() == Role.ADMIN;

        if (!isCustomer && !isDriver && !isAdmin) {
            throw new ApiException(HttpStatus.FORBIDDEN, "You cannot cancel this ride");
        }
        if (ride.getStatus() == RideStatus.COMPLETED || ride.getStatus() == RideStatus.CANCELLED) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Ride is already " + ride.getStatus());
        }

        ride.setStatus(RideStatus.CANCELLED);
        ride.setCancellationReason(req != null && req.reason() != null && !req.reason().isBlank()
                ? req.reason().trim()
                : "Cancelled by " + actor.getRole().name().toLowerCase());

        if (ride.getCab() != null) {
            Cab cab = ride.getCab();
            cab.setStatus(CabStatus.AVAILABLE);
            cabRepository.save(cab);
        }

        paymentService.refundRideIfPaid(ride);

        RideResponse response = toRideResponse(rideRepository.save(ride));
        broadcastRideUpdate(response);
        return response;
    }

    @Transactional
    public RideResponse rateRide(Long rideId, RatingRequest req, String customerEmail) {
        Ride ride = rideRepository.findById(rideId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Ride not found"));
        if (!ride.getCustomer().getEmail().equals(customerEmail)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only the customer can rate this ride");
        }
        if (ride.getStatus() != RideStatus.COMPLETED) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Only completed rides can be rated");
        }

        ride.setRating(req.rating());
        ride.setFeedback(req.feedback());
        Ride saved = rideRepository.save(ride);

        if (saved.getDriver() != null) {
            DriverProfile dp = saved.getDriver();
            List<Ride> ratedRides = rideRepository.findByDriverIdOrderByRequestedAtDesc(dp.getId()).stream()
                    .filter(r -> r.getRating() != null)
                    .toList();
            double avg = ratedRides.stream().mapToInt(Ride::getRating).average().orElse(5.0);
            dp.setAverageRating(Math.round(avg * 100.0) / 100.0);
            driverProfileRepository.save(dp);
        }

        return toRideResponse(saved);
    }

    public RideResponse getRideById(Long rideId, String actorEmail) {
        User actor = userRepository.findByEmail(actorEmail)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "User not found"));
        Ride ride = rideRepository.findById(rideId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Ride not found"));

        boolean isCustomer = ride.getCustomer().getId().equals(actor.getId());
        boolean isDriver = ride.getDriver() != null && ride.getDriver().getUser().getId().equals(actor.getId());
        boolean isAdmin = actor.getRole() == Role.ADMIN;

        if (!isCustomer && !isDriver && !isAdmin) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Access denied to this ride");
        }
        return toRideResponse(ride);
    }

    public List<RideResponse> getMyRides(String userEmail) {
        User user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "User not found"));
        if (user.getRole() == Role.DRIVER) {
            DriverProfile dp = driverProfileRepository.findByUserId(user.getId())
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Driver profile not found"));
            return rideRepository.findByDriverIdOrderByRequestedAtDesc(dp.getId()).stream()
                    .map(this::toRideResponse)
                    .toList();
        }
        if (user.getRole() == Role.ADMIN) {
            return rideRepository.findAllByOrderByRequestedAtDesc().stream()
                    .map(this::toRideResponse)
                    .toList();
        }
        return rideRepository.findByCustomerIdOrderByRequestedAtDesc(user.getId()).stream()
                .map(this::toRideResponse)
                .toList();
    }

    public List<RideResponse> getOpenRequests() {
        return rideRepository.findByStatusOrderByRequestedAtDesc(RideStatus.REQUESTED).stream()
                .map(this::toRideResponse)
                .toList();
    }

    public List<LocationHistory> getRideLocationHistory(Long rideId) {
        return locationHistoryRepository.findByRideIdOrderByRecordedAtAsc(rideId);
    }

    public void broadcastRideUpdate(RideResponse response) {
        messagingTemplate.convertAndSend("/topic/rides/" + response.id() + "/status", response);
        messagingTemplate.convertAndSend("/topic/rides/updates", response);
        if (response.status() == RideStatus.REQUESTED) {
            messagingTemplate.convertAndSend("/topic/rides/requests", response);
        }
    }

    private Ride getDriverOwnedRide(Long rideId, String driverEmail) {
        DriverProfile driver = driverProfileRepository.findByUserEmail(driverEmail)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Driver profile not found"));
        Ride ride = rideRepository.findById(rideId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Ride not found"));
        if (ride.getDriver() == null || !ride.getDriver().getId().equals(driver.getId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "You are not the assigned driver for this ride");
        }
        return ride;
    }

    @Transactional
    public RideResponse assignDriverByAdmin(Long rideId, Long driverId) {
        Ride ride = rideRepository.findById(rideId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Ride not found"));
        if (ride.getStatus() != RideStatus.REQUESTED && ride.getStatus() != RideStatus.DRIVER_ASSIGNED) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Can only assign or reassign rides in REQUESTED or DRIVER_ASSIGNED status");
        }

        DriverProfile driver = driverProfileRepository.findById(driverId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Driver not found"));
        if (!driver.getUser().isActive()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Selected driver account is suspended");
        }

        boolean driverBusy = rideRepository.findByDriverIdOrderByRequestedAtDesc(driver.getId()).stream()
                .anyMatch(r -> !r.getId().equals(rideId) && ACTIVE_STATUSES.contains(r.getStatus()));
        if (driverBusy) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Selected driver already has another active ride");
        }

        List<Cab> availableCabs = cabRepository.findByDriverId(driver.getId()).stream()
                .filter(c -> c.getStatus() == CabStatus.AVAILABLE)
                .toList();
        if (availableCabs.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Selected driver does not have an available cab");
        }

        if (ride.getCab() != null) {
            Cab previousCab = ride.getCab();
            previousCab.setStatus(CabStatus.AVAILABLE);
            cabRepository.save(previousCab);
        }

        Cab chosen = availableCabs.stream()
                .filter(c -> c.getCategory() == ride.getCabCategory())
                .findFirst()
                .orElse(availableCabs.get(0));

        assignCabAndDriver(ride, chosen);
        RideResponse response = toRideResponse(rideRepository.save(ride));
        broadcastRideUpdate(response);
        return response;
    }

    private void assignCabAndDriver(Ride ride, Cab cab) {
        cab.setStatus(CabStatus.ON_TRIP);
        cabRepository.save(cab);
        ride.setCab(cab);
        ride.setDriver(cab.getDriver());
        ride.setStatus(RideStatus.DRIVER_ASSIGNED);
    }

    private Cab findNearestAvailableCab(CabCategory category, double pickupLat, double pickupLng) {
        return cabRepository.findByStatusAndCategory(CabStatus.AVAILABLE, category).stream()
                .filter(c -> c.getDriver() != null && c.getDriver().isOnline())
                .min(Comparator.comparingDouble(c ->
                        geoService.calculateDistanceKm(pickupLat, pickupLng, c.getCurrentLat(), c.getCurrentLng())))
                .orElse(null);
    }

    private double computeSurgeMultiplier() {
        long activeRides = rideRepository.countByStatusIn(ACTIVE_STATUSES);
        long availableCabs = cabRepository.countByStatus(CabStatus.AVAILABLE);
        if (availableCabs == 0 || activeRides > availableCabs * 2) return 1.3;
        if (activeRides > availableCabs) return 1.15;
        return 1.0;
    }

    private PromoCode resolvePromo(String code) {
        if (code == null || code.isBlank()) return null;
        return promoCodeRepository.findByCodeIgnoreCaseAndActiveTrue(code.trim()).orElse(null);
    }

    private BigDecimal computeDiscount(BigDecimal fare, PromoCode promo) {
        if (promo == null) return BigDecimal.ZERO;
        BigDecimal pctDiscount = fare.multiply(BigDecimal.valueOf(promo.getDiscountPercent()))
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        return pctDiscount.min(promo.getMaxDiscount());
    }

    public RideResponse toRideResponse(Ride r) {
        DriverProfile dp = r.getDriver();
        Cab cab = r.getCab();
        return new RideResponse(
                r.getId(),
                r.getCustomer().getId(),
                r.getCustomer().getFullName(),
                r.getCustomer().getPhone(),
                dp != null ? dp.getId() : null,
                dp != null ? dp.getUser().getFullName() : null,
                dp != null ? dp.getUser().getPhone() : null,
                dp != null ? dp.getAverageRating() : null,
                dp != null ? dp.getCurrentLat() : null,
                dp != null ? dp.getCurrentLng() : null,
                cab != null ? cab.getId() : null,
                cab != null ? cab.getPlateNumber() : null,
                cab != null ? cab.getMake() + " " + cab.getModel() : null,
                cab != null ? cab.getColor() : null,
                r.getCabCategory(),
                r.getPickupAddress(),
                r.getPickupLat(),
                r.getPickupLng(),
                r.getDropAddress(),
                r.getDropLat(),
                r.getDropLng(),
                r.getDistanceKm(),
                r.getEstimatedDurationMin(),
                r.getEstimatedFare(),
                r.getDiscountAmount(),
                r.getFinalFare(),
                r.getPromoCode(),
                r.getRideOtp(),
                r.getStatus(),
                r.getPaymentMethod(),
                r.getPaymentStatus(),
                r.getCancellationReason(),
                r.getRating(),
                r.getFeedback(),
                r.getRequestedAt(),
                r.getStartedAt(),
                r.getCompletedAt()
        );
    }
}
