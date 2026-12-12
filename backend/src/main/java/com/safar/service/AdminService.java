package com.safar.service;

import com.safar.dto.AdminDtos.*;
import com.safar.dto.PaymentDtos.PaymentResponse;
import com.safar.dto.RideDtos.CancelRideRequest;
import com.safar.dto.RideDtos.RideResponse;
import com.safar.dto.ValidationPatterns;
import com.safar.exception.ApiException;
import com.safar.model.*;
import com.safar.model.enums.*;
import com.safar.repository.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Service
public class AdminService {

    private static final List<RideStatus> ACTIVE_RIDE_STATUSES = List.of(
            RideStatus.REQUESTED, RideStatus.DRIVER_ASSIGNED, RideStatus.ARRIVING, RideStatus.IN_PROGRESS
    );

    private final UserRepository userRepository;
    private final DriverProfileRepository driverProfileRepository;
    private final CabRepository cabRepository;
    private final RideRepository rideRepository;
    private final PromoCodeRepository promoCodeRepository;
    private final PaymentRepository paymentRepository;
    private final WalletTransactionRepository walletTransactionRepository;
    private final PasswordEncoder passwordEncoder;
    private final CabService cabService;
    private final RideService rideService;
    private final PaymentService paymentService;

    public AdminService(
            UserRepository userRepository,
            DriverProfileRepository driverProfileRepository,
            CabRepository cabRepository,
            RideRepository rideRepository,
            PromoCodeRepository promoCodeRepository,
            PaymentRepository paymentRepository,
            WalletTransactionRepository walletTransactionRepository,
            PasswordEncoder passwordEncoder,
            CabService cabService,
            RideService rideService,
            PaymentService paymentService) {
        this.userRepository = userRepository;
        this.driverProfileRepository = driverProfileRepository;
        this.cabRepository = cabRepository;
        this.rideRepository = rideRepository;
        this.promoCodeRepository = promoCodeRepository;
        this.paymentRepository = paymentRepository;
        this.walletTransactionRepository = walletTransactionRepository;
        this.passwordEncoder = passwordEncoder;
        this.cabService = cabService;
        this.rideService = rideService;
        this.paymentService = paymentService;
    }

    public AdminDashboardResponse getDashboard() {
        long totalCustomers = userRepository.countByRole(Role.CUSTOMER);
        long totalDrivers = userRepository.countByRole(Role.DRIVER);
        long onlineDrivers = driverProfileRepository.countByOnlineTrue();
        long totalCabs = cabRepository.count();
        long availableCabs = cabRepository.countByStatus(CabStatus.AVAILABLE);
        long activeRides = rideRepository.countByStatusIn(ACTIVE_RIDE_STATUSES);
        long completedRides = rideRepository.countByStatus(RideStatus.COMPLETED);
        long cancelledRides = rideRepository.countByStatus(RideStatus.CANCELLED);

        List<Ride> allRides = rideRepository.findAllByOrderByRequestedAtDesc();
        BigDecimal totalRevenue = allRides.stream()
                .filter(r -> r.getStatus() == RideStatus.COMPLETED && r.getPaymentStatus() == PaymentStatus.SUCCESS)
                .map(Ride::getFinalFare)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        List<PaymentResponse> recentPayments = paymentRepository.findAllByOrderByCreatedAtDesc().stream()
                .limit(50)
                .map(paymentService::toPaymentResponse)
                .toList();

        return new AdminDashboardResponse(
                totalCustomers,
                totalDrivers,
                onlineDrivers,
                totalCabs,
                availableCabs,
                activeRides,
                completedRides,
                cancelledRides,
                totalRevenue,
                cabService.getAllCabs(),
                allRides.stream().limit(50).map(rideService::toRideResponse).toList(),
                getAllCustomers(allRides),
                getAllDrivers(),
                recentPayments,
                getAllAdmins()
        );
    }

    public List<AdminUserView> getAllAdmins() {
        return userRepository.findAll().stream()
                .filter(u -> u.getRole() == Role.ADMIN)
                .sorted(Comparator.comparing(User::getCreatedAt).reversed())
                .map(u -> new AdminUserView(
                        u.getId(), u.getFullName(), u.getEmail(), u.getPhone(), u.isActive(), u.getCreatedAt()
                ))
                .toList();
    }

    @Transactional
    public AdminUserView createAdmin(CreateAdminRequest req) {
        String email = req.email().trim().toLowerCase();
        String phone = ValidationPatterns.normalizePhone(req.phone());
        if (userRepository.existsByEmail(email)) {
            throw new ApiException(HttpStatus.CONFLICT, "An account with this email already exists");
        }
        if (userRepository.existsByPhone(phone)) {
            throw new ApiException(HttpStatus.CONFLICT, "An account with this mobile number already exists");
        }

        User adminUser = new User();
        adminUser.setFullName(req.fullName().trim());
        adminUser.setEmail(email);
        adminUser.setPhone(phone);
        adminUser.setPasswordHash(passwordEncoder.encode(req.password()));
        adminUser.setRole(Role.ADMIN);
        adminUser.setWalletBalance(BigDecimal.ZERO);
        adminUser.setAvatarColor("#6366f1");
        adminUser.setActive(true);
        User saved = userRepository.save(adminUser);

        return new AdminUserView(
                saved.getId(), saved.getFullName(), saved.getEmail(), saved.getPhone(), saved.isActive(), saved.getCreatedAt()
        );
    }

    @Transactional
    public void deleteAdmin(Long userId, String actorEmail) {
        User target = userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Admin user not found"));
        if (target.getRole() != Role.ADMIN) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "User is not an admin");
        }
        if (target.getEmail().equalsIgnoreCase(actorEmail)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "You cannot delete your own active admin account");
        }
        userRepository.delete(target);
    }

    public List<CustomerAdminView> getAllCustomers() {
        return getAllCustomers(rideRepository.findAllByOrderByRequestedAtDesc());
    }

    private List<CustomerAdminView> getAllCustomers(List<Ride> allRides) {
        return userRepository.findAll().stream()
                .filter(u -> u.getRole() == Role.CUSTOMER)
                .sorted(Comparator.comparing(User::getCreatedAt).reversed())
                .map(u -> {
                    List<Ride> custRides = allRides.stream()
                            .filter(r -> r.getCustomer() != null && r.getCustomer().getId().equals(u.getId()))
                            .toList();
                    BigDecimal spent = custRides.stream()
                            .filter(r -> r.getStatus() == RideStatus.COMPLETED && r.getPaymentStatus() == PaymentStatus.SUCCESS)
                            .map(Ride::getFinalFare)
                            .reduce(BigDecimal.ZERO, BigDecimal::add);
                    return new CustomerAdminView(
                            u.getId(),
                            u.getFullName(),
                            u.getEmail(),
                            u.getPhone(),
                            u.getWalletBalance(),
                            u.isActive(),
                            custRides.size(),
                            spent,
                            u.getCreatedAt()
                    );
                })
                .toList();
    }

    public List<DriverAdminView> getAllDrivers() {
        return driverProfileRepository.findAll().stream()
                .sorted(Comparator.comparing(dp -> dp.getUser().getCreatedAt(), Comparator.reverseOrder()))
                .map(this::toDriverAdminView)
                .toList();
    }

    private DriverAdminView toDriverAdminView(DriverProfile dp) {
        User u = dp.getUser();
        List<String> plates = cabRepository.findByDriverId(dp.getId()).stream()
                .map(Cab::getPlateNumber)
                .toList();
        return new DriverAdminView(
                dp.getId(),
                u.getId(),
                u.getFullName(),
                u.getEmail(),
                u.getPhone(),
                dp.getLicenseNumber(),
                dp.isOnline(),
                u.isActive(),
                dp.getAverageRating(),
                dp.getTotalRides(),
                dp.getTotalEarnings(),
                plates,
                u.getCreatedAt()
        );
    }

    @Transactional
    public CustomerAdminView updateCustomer(Long userId, UpdateCustomerRequest req) {
        User customer = userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Customer not found"));
        if (customer.getRole() != Role.CUSTOMER) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "User is not a customer");
        }

        if (req.fullName() != null && !req.fullName().isBlank()) {
            customer.setFullName(req.fullName().trim());
        }
        if (req.phone() != null && !req.phone().isBlank()) {
            String newPhone = ValidationPatterns.normalizePhone(req.phone());
            if (!newPhone.equals(customer.getPhone()) && userRepository.existsByPhone(newPhone)) {
                throw new ApiException(HttpStatus.CONFLICT, "Mobile number already in use");
            }
            customer.setPhone(newPhone);
        }
        if (req.active() != null) {
            customer.setActive(req.active());
        }
        if (req.walletBalance() != null && req.walletBalance().compareTo(BigDecimal.ZERO) >= 0) {
            BigDecimal diff = req.walletBalance().subtract(customer.getWalletBalance());
            if (diff.compareTo(BigDecimal.ZERO) != 0) {
                customer.setWalletBalance(req.walletBalance());
                WalletTransaction tx = new WalletTransaction();
                tx.setUser(customer);
                tx.setAmount(diff.abs());
                tx.setType(diff.compareTo(BigDecimal.ZERO) > 0 ? WalletTxType.CREDIT : WalletTxType.DEBIT);
                tx.setDescription("Admin wallet balance adjustment");
                tx.setReferenceId("ADMIN-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
                walletTransactionRepository.save(tx);
            }
        }

        User saved = userRepository.save(customer);
        List<Ride> custRides = rideRepository.findByCustomerIdOrderByRequestedAtDesc(saved.getId());
        BigDecimal spent = custRides.stream()
                .filter(r -> r.getStatus() == RideStatus.COMPLETED && r.getPaymentStatus() == PaymentStatus.SUCCESS)
                .map(Ride::getFinalFare)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        return new CustomerAdminView(
                saved.getId(), saved.getFullName(), saved.getEmail(), saved.getPhone(),
                saved.getWalletBalance(), saved.isActive(), custRides.size(), spent, saved.getCreatedAt()
        );
    }

    @Transactional
    public CustomerAdminView adjustCustomerWallet(Long userId, WalletAdjustRequest req) {
        User customer = userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Customer not found"));
        if (customer.getRole() != Role.CUSTOMER) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Wallet adjustments are only supported for customers");
        }

        String txType = req.type().trim().toUpperCase();
        if ("DEBIT".equals(txType)) {
            if (customer.getWalletBalance().compareTo(req.amount()) < 0) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Debit amount exceeds customer wallet balance");
            }
            customer.setWalletBalance(customer.getWalletBalance().subtract(req.amount()));
        } else if ("CREDIT".equals(txType)) {
            customer.setWalletBalance(customer.getWalletBalance().add(req.amount()));
        } else {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Type must be CREDIT or DEBIT");
        }

        User saved = userRepository.save(customer);
        WalletTransaction tx = new WalletTransaction();
        tx.setUser(saved);
        tx.setAmount(req.amount());
        tx.setType("CREDIT".equals(txType) ? WalletTxType.CREDIT : WalletTxType.DEBIT);
        tx.setDescription(req.reason() != null && !req.reason().isBlank()
                ? "Admin adjustment: " + req.reason().trim()
                : "Admin wallet " + txType.toLowerCase());
        tx.setReferenceId("ADMIN-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        walletTransactionRepository.save(tx);

        List<Ride> custRides = rideRepository.findByCustomerIdOrderByRequestedAtDesc(saved.getId());
        BigDecimal spent = custRides.stream()
                .filter(r -> r.getStatus() == RideStatus.COMPLETED && r.getPaymentStatus() == PaymentStatus.SUCCESS)
                .map(Ride::getFinalFare)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        return new CustomerAdminView(
                saved.getId(), saved.getFullName(), saved.getEmail(), saved.getPhone(),
                saved.getWalletBalance(), saved.isActive(), custRides.size(), spent, saved.getCreatedAt()
        );
    }

    @Transactional
    public DriverAdminView createDriver(CreateDriverRequest req) {
        String email = req.email().trim().toLowerCase();
        String phone = ValidationPatterns.normalizePhone(req.phone());
        if (userRepository.existsByEmail(email)) {
            throw new ApiException(HttpStatus.CONFLICT, "An account with this email already exists");
        }
        if (userRepository.existsByPhone(phone)) {
            throw new ApiException(HttpStatus.CONFLICT, "An account with this mobile number already exists");
        }

        User driverUser = new User();
        driverUser.setFullName(req.fullName().trim());
        driverUser.setEmail(email);
        driverUser.setPhone(phone);
        driverUser.setPasswordHash(passwordEncoder.encode(req.password()));
        driverUser.setRole(Role.DRIVER);
        driverUser.setWalletBalance(BigDecimal.ZERO);
        driverUser.setAvatarColor("#f59e0b");
        driverUser.setActive(true);
        User savedUser = userRepository.save(driverUser);

        DriverProfile dp = new DriverProfile();
        dp.setUser(savedUser);
        dp.setLicenseNumber(req.licenseNumber().trim().toUpperCase());
        dp.setOnline(true);
        dp.setCurrentLat(12.9716);
        dp.setCurrentLng(77.5946);
        DriverProfile savedProfile = driverProfileRepository.save(dp);

        return toDriverAdminView(savedProfile);
    }

    @Transactional
    public DriverAdminView updateDriver(Long driverId, UpdateDriverRequest req) {
        DriverProfile dp = driverProfileRepository.findById(driverId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Driver not found"));
        User user = dp.getUser();

        if (req.fullName() != null && !req.fullName().isBlank()) {
            user.setFullName(req.fullName().trim());
        }
        if (req.phone() != null && !req.phone().isBlank()) {
            String newPhone = ValidationPatterns.normalizePhone(req.phone());
            if (!newPhone.equals(user.getPhone()) && userRepository.existsByPhone(newPhone)) {
                throw new ApiException(HttpStatus.CONFLICT, "Mobile number already in use");
            }
            user.setPhone(newPhone);
        }
        if (req.active() != null) {
            user.setActive(req.active());
            if (!req.active()) {
                dp.setOnline(false);
            }
        }
        if (req.licenseNumber() != null && !req.licenseNumber().isBlank()) {
            dp.setLicenseNumber(req.licenseNumber().trim().toUpperCase());
        }
        if (req.online() != null) {
            dp.setOnline(req.online() && user.isActive());
        }
        if (req.averageRating() != null && req.averageRating() >= 1.0 && req.averageRating() <= 5.0) {
            dp.setAverageRating(Math.round(req.averageRating() * 100.0) / 100.0);
        }

        userRepository.save(user);
        return toDriverAdminView(driverProfileRepository.save(dp));
    }

    @Transactional
    public DriverAdminView toggleDriverOnline(Long driverId) {
        DriverProfile dp = driverProfileRepository.findById(driverId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Driver not found"));
        if (!dp.getUser().isActive() && !dp.isOnline()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Activate driver account before setting them online");
        }
        dp.setOnline(!dp.isOnline());
        return toDriverAdminView(driverProfileRepository.save(dp));
    }

    @Transactional
    public void toggleUserActiveStatus(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "User not found"));
        if (user.getRole() == Role.ADMIN) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Cannot suspend an admin account");
        }
        boolean nextActive = !user.isActive();
        user.setActive(nextActive);
        userRepository.save(user);

        if (!nextActive && user.getRole() == Role.DRIVER) {
            driverProfileRepository.findByUserId(user.getId()).ifPresent(dp -> {
                dp.setOnline(false);
                driverProfileRepository.save(dp);
            });
        }
    }

    @Transactional
    public void deleteUser(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "User not found"));
        if (user.getRole() == Role.ADMIN) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Cannot delete an admin account");
        }

        if (user.getRole() == Role.CUSTOMER) {
            List<Ride> custRides = rideRepository.findByCustomerIdOrderByRequestedAtDesc(user.getId());
            boolean hasActive = custRides.stream().anyMatch(r -> ACTIVE_RIDE_STATUSES.contains(r.getStatus()));
            if (hasActive) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Cancel customer's active ride before deleting account");
            }
            List<Payment> custPayments = paymentRepository.findByUserIdOrderByCreatedAtDesc(user.getId());
            if (!custPayments.isEmpty()) {
                paymentRepository.deleteAll(custPayments);
            }
            if (!custRides.isEmpty()) {
                for (Ride r : custRides) {
                    paymentRepository.findFirstByRideIdOrderByCreatedAtDesc(r.getId()).ifPresent(paymentRepository::delete);
                }
                rideRepository.deleteAll(custRides);
            }
            List<WalletTransaction> txs = walletTransactionRepository.findByUserIdOrderByCreatedAtDesc(user.getId());
            if (!txs.isEmpty()) {
                walletTransactionRepository.deleteAll(txs);
            }
            userRepository.delete(user);
            return;
        }

        // Driver deletion: check active rides, detach cabs and completed rides
        DriverProfile dp = driverProfileRepository.findByUserId(user.getId()).orElse(null);
        if (dp != null) {
            List<Ride> driverRides = rideRepository.findByDriverIdOrderByRequestedAtDesc(dp.getId());
            boolean hasActive = driverRides.stream().anyMatch(r -> ACTIVE_RIDE_STATUSES.contains(r.getStatus()));
            if (hasActive) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Complete or cancel driver's active ride before deleting account");
            }
            for (Ride r : driverRides) {
                r.setDriver(null);
                rideRepository.save(r);
            }
            for (Cab cab : cabRepository.findByDriverId(dp.getId())) {
                cab.setDriver(null);
                cabRepository.save(cab);
            }
            driverProfileRepository.delete(dp);
        }
        userRepository.delete(user);
    }

    @Transactional
    public RideResponse assignDriverToRide(Long rideId, Long driverId) {
        return rideService.assignDriverByAdmin(rideId, driverId);
    }

    @Transactional
    public RideResponse cancelRideAsAdmin(Long rideId, String reason, String adminEmail) {
        return rideService.cancelRide(rideId, new CancelRideRequest(reason), adminEmail);
    }

    public List<PromoCode> getAllPromos() {
        return promoCodeRepository.findAll();
    }

    public List<PromoCode> getActivePromos() {
        return promoCodeRepository.findAll().stream()
                .filter(PromoCode::isActive)
                .toList();
    }

    @Transactional
    public PromoCode createPromo(CreatePromoRequest req) {
        String code = req.code().trim().toUpperCase();
        if (promoCodeRepository.findByCodeIgnoreCase(code).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "Promo code " + code + " already exists");
        }
        PromoCode promo = new PromoCode();
        promo.setCode(code);
        promo.setDiscountPercent(req.discountPercent());
        promo.setMaxDiscount(req.maxDiscount());
        promo.setActive(true);
        promo.setDescription(req.description() != null && !req.description().isBlank()
                ? req.description().trim()
                : req.discountPercent() + "% off up to ₹" + req.maxDiscount());
        return promoCodeRepository.save(promo);
    }

    @Transactional
    public PromoCode togglePromo(Long promoId) {
        PromoCode promo = promoCodeRepository.findById(promoId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Promo code not found"));
        promo.setActive(!promo.isActive());
        return promoCodeRepository.save(promo);
    }

    @Transactional
    public void deletePromo(Long promoId) {
        PromoCode promo = promoCodeRepository.findById(promoId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Promo code not found"));
        promoCodeRepository.delete(promo);
    }
}
