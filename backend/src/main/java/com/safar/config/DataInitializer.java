package com.safar.config;

import com.safar.model.*;
import com.safar.model.enums.*;
import com.safar.repository.*;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Configuration
public class DataInitializer {

    @Bean
    CommandLineRunner seedDatabase(
            UserRepository userRepository,
            DriverProfileRepository driverProfileRepository,
            CabRepository cabRepository,
            PromoCodeRepository promoCodeRepository,
            RideRepository rideRepository,
            WalletTransactionRepository walletTransactionRepository,
            PasswordEncoder passwordEncoder) {
        return args -> {
            if (userRepository.count() > 0) {
                return;
            }

            // 1. Seed Users (Customer, Drivers, Admin)
            User customer = createUser(userRepository, passwordEncoder,
                    "Aarav Sharma", "customer@safar.com", "+919876543210",
                    "password123", Role.CUSTOMER, new BigDecimal("1250.00"), "#10b981");

            WalletTransaction welcomeTx = new WalletTransaction();
            welcomeTx.setUser(customer);
            welcomeTx.setAmount(new BigDecimal("1250.00"));
            welcomeTx.setType(WalletTxType.CREDIT);
            welcomeTx.setDescription("Initial Safar Wallet Balance");
            welcomeTx.setReferenceId("SEED-WALLET-1");
            walletTransactionRepository.save(welcomeTx);

            User admin = createUser(userRepository, passwordEncoder,
                    "Priya Nair", "admin@safar.com", "+919876500001",
                    "password123", Role.ADMIN, BigDecimal.ZERO, "#6366f1");

            User driverUser1 = createUser(userRepository, passwordEncoder,
                    "Vikram Rathore", "driver@safar.com", "+919876511111",
                    "password123", Role.DRIVER, BigDecimal.ZERO, "#f59e0b");

            User driverUser2 = createUser(userRepository, passwordEncoder,
                    "Rohan Kulkarni", "rohan.driver@safar.com", "+919876522222",
                    "password123", Role.DRIVER, BigDecimal.ZERO, "#f59e0b");

            User driverUser3 = createUser(userRepository, passwordEncoder,
                    "Suresh Gowda", "suresh.driver@safar.com", "+919876533333",
                    "password123", Role.DRIVER, BigDecimal.ZERO, "#f59e0b");

            User driverUser4 = createUser(userRepository, passwordEncoder,
                    "Meera Krishnan", "meera.driver@safar.com", "+919876544444",
                    "password123", Role.DRIVER, BigDecimal.ZERO, "#f59e0b");

            // 2. Seed Driver Profiles (Bengaluru coordinates around MG Road, Indiranagar, Koramangala, HSR)
            DriverProfile dp1 = createDriver(driverProfileRepository, driverUser1, "KA-01-DL-8841", 12.9742, 77.6062, 4.92, 148, new BigDecimal("42850.00"));
            DriverProfile dp2 = createDriver(driverProfileRepository, driverUser2, "KA-03-DL-3319", 12.9352, 77.6245, 4.85, 92, new BigDecimal("29100.00"));
            DriverProfile dp3 = createDriver(driverProfileRepository, driverUser3, "KA-05-DL-5520", 12.9784, 77.6408, 4.78, 210, new BigDecimal("54200.00"));
            DriverProfile dp4 = createDriver(driverProfileRepository, driverUser4, "KA-02-DL-9910", 12.9592, 77.5750, 4.96, 67, new BigDecimal("38900.00"));

            // 3. Seed Fleet Cabs across all categories
            createCab(cabRepository, "KA-01-AB-1024", "Maruti", "Swift Dzire", "Pearl White", CabCategory.SEDAN, 4, CabStatus.AVAILABLE, 12.9742, 77.6062, dp1);
            createCab(cabRepository, "KA-03-XY-4412", "Hyundai", "i20", "Titan Grey", CabCategory.MINI, 4, CabStatus.AVAILABLE, 12.9352, 77.6245, dp2);
            createCab(cabRepository, "KA-05-AU-7781", "Bajaj", "RE Compact", "Yellow & Black", CabCategory.AUTO, 3, CabStatus.AVAILABLE, 12.9784, 77.6408, dp3);
            createCab(cabRepository, "KA-02-LX-9001", "Toyota", "Innova Crysta", "Silver", CabCategory.SUV, 6, CabStatus.AVAILABLE, 12.9592, 77.5750, dp4);
            createCab(cabRepository, "KA-01-EX-0007", "Mercedes-Benz", "E-Class", "Obsidian Black", CabCategory.LUXURY, 4, CabStatus.MAINTENANCE, 12.9685, 77.5980, dp4);

            // 4. Seed Promo Codes
            createPromo(promoCodeRepository, "WELCOME50", 50, new BigDecimal("150.00"), "50% off up to ₹150 on your ride");
            createPromo(promoCodeRepository, "RIDE20", 20, new BigDecimal("100.00"), "Flat 20% off up to ₹100");
            createPromo(promoCodeRepository, "BLR10", 10, new BigDecimal("75.00"), "10% city commuter discount");

            // 5. Seed a sample completed historical ride
            Ride sampleRide = new Ride();
            sampleRide.setCustomer(customer);
            sampleRide.setDriver(dp1);
            sampleRide.setCab(cabRepository.findByDriverId(dp1.getId()).get(0));
            sampleRide.setCabCategory(CabCategory.SEDAN);
            sampleRide.setPickupAddress("MG Road Metro Station, Bengaluru");
            sampleRide.setPickupLat(12.9756);
            sampleRide.setPickupLng(77.6066);
            sampleRide.setDropAddress("Indiranagar 100ft Road, Bengaluru");
            sampleRide.setDropLat(12.9784);
            sampleRide.setDropLng(77.6408);
            sampleRide.setDistanceKm(4.6);
            sampleRide.setEstimatedDurationMin(14);
            sampleRide.setEstimatedFare(new BigDecimal("187.80"));
            sampleRide.setDiscountAmount(new BigDecimal("37.56"));
            sampleRide.setFinalFare(new BigDecimal("150.24"));
            sampleRide.setPromoCode("RIDE20");
            sampleRide.setRideOtp("4821");
            sampleRide.setStatus(RideStatus.COMPLETED);
            sampleRide.setPaymentMethod(PaymentMethod.UPI);
            sampleRide.setPaymentStatus(PaymentStatus.SUCCESS);
            sampleRide.setRating(5);
            sampleRide.setFeedback("Smooth ride, very courteous driver!");
            sampleRide.setRequestedAt(Instant.now().minus(2, ChronoUnit.HOURS));
            sampleRide.setStartedAt(Instant.now().minus(110, ChronoUnit.MINUTES));
            sampleRide.setCompletedAt(Instant.now().minus(95, ChronoUnit.MINUTES));
            rideRepository.save(sampleRide);
        };
    }

    private User createUser(UserRepository repo, PasswordEncoder encoder, String name, String email,
                            String phone, String rawPwd, Role role, BigDecimal wallet, String color) {
        User u = new User();
        u.setFullName(name);
        u.setEmail(email);
        u.setPhone(phone);
        u.setPasswordHash(encoder.encode(rawPwd));
        u.setRole(role);
        u.setWalletBalance(wallet);
        u.setAvatarColor(color);
        return repo.save(u);
    }

    private DriverProfile createDriver(DriverProfileRepository repo, User user, String license,
                                       double lat, double lng, double rating, int totalRides, BigDecimal earnings) {
        DriverProfile dp = new DriverProfile();
        dp.setUser(user);
        dp.setLicenseNumber(license);
        dp.setOnline(true);
        dp.setCurrentLat(lat);
        dp.setCurrentLng(lng);
        dp.setAverageRating(rating);
        dp.setTotalRides(totalRides);
        dp.setTotalEarnings(earnings);
        return repo.save(dp);
    }

    private void createCab(CabRepository repo, String plate, String make, String model, String color,
                           CabCategory category, int capacity, CabStatus status, double lat, double lng, DriverProfile driver) {
        Cab c = new Cab();
        c.setPlateNumber(plate);
        c.setMake(make);
        c.setModel(model);
        c.setColor(color);
        c.setCategory(category);
        c.setCapacity(capacity);
        c.setStatus(status);
        c.setCurrentLat(lat);
        c.setCurrentLng(lng);
        c.setDriver(driver);
        repo.save(c);
    }

    private void createPromo(PromoCodeRepository repo, String code, int pct, BigDecimal maxDisc, String desc) {
        PromoCode p = new PromoCode();
        p.setCode(code);
        p.setDiscountPercent(pct);
        p.setMaxDiscount(maxDisc);
        p.setActive(true);
        p.setDescription(desc);
        repo.save(p);
    }
}
