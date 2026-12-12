package com.safar.service;

import com.safar.dto.AuthDtos.*;
import com.safar.dto.ValidationPatterns;
import com.safar.exception.ApiException;
import com.safar.model.DriverProfile;
import com.safar.model.User;
import com.safar.model.WalletTransaction;
import com.safar.model.enums.Role;
import com.safar.model.enums.WalletTxType;
import com.safar.repository.DriverProfileRepository;
import com.safar.repository.UserRepository;
import com.safar.repository.WalletTransactionRepository;
import com.safar.security.JwtService;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Map;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final DriverProfileRepository driverProfileRepository;
    private final WalletTransactionRepository walletTransactionRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuthenticationManager authenticationManager;

    public AuthService(
            UserRepository userRepository,
            DriverProfileRepository driverProfileRepository,
            WalletTransactionRepository walletTransactionRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            AuthenticationManager authenticationManager) {
        this.userRepository = userRepository;
        this.driverProfileRepository = driverProfileRepository;
        this.walletTransactionRepository = walletTransactionRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.authenticationManager = authenticationManager;
    }

    @Transactional
    public AuthResponse register(RegisterRequest req) {
        String email = req.email().trim().toLowerCase();
        String phone = ValidationPatterns.normalizePhone(req.phone());

        if (userRepository.existsByEmail(email)) {
            throw new ApiException(HttpStatus.CONFLICT, "An account with this email already exists");
        }
        if (userRepository.existsByPhone(phone)) {
            throw new ApiException(HttpStatus.CONFLICT, "An account with this mobile number already exists");
        }

        String validatedLicense = null;
        if (req.role() == Role.DRIVER) {
            if (req.licenseNumber() == null || req.licenseNumber().isBlank()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Driving License (DL) number is required for drivers");
            }
            validatedLicense = req.licenseNumber().trim().toUpperCase();
            if (!ValidationPatterns.DL_PATTERN.matcher(validatedLicense).matches()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Enter a valid Driving License number (e.g. KA-01-DL-8841 or UP3220200012345)");
            }
        }

        User user = new User();
        user.setFullName(req.fullName().trim());
        user.setEmail(email);
        user.setPhone(phone);
        user.setPasswordHash(passwordEncoder.encode(req.password()));
        user.setRole(req.role());
        // Welcome wallet credit for new customers
        BigDecimal welcomeBonus = req.role() == Role.CUSTOMER ? new BigDecimal("500.00") : BigDecimal.ZERO;
        user.setWalletBalance(welcomeBonus);
        user.setAvatarColor(switch (req.role()) {
            case CUSTOMER -> "#10b981";
            case DRIVER -> "#f59e0b";
            case ADMIN -> "#6366f1";
        });

        User saved = userRepository.save(user);

        if (welcomeBonus.compareTo(BigDecimal.ZERO) > 0) {
            WalletTransaction tx = new WalletTransaction();
            tx.setUser(saved);
            tx.setAmount(welcomeBonus);
            tx.setType(WalletTxType.CREDIT);
            tx.setDescription("Welcome Bonus Credit");
            tx.setReferenceId("WELCOME-" + saved.getId());
            walletTransactionRepository.save(tx);
        }

        if (req.role() == Role.DRIVER) {
            DriverProfile profile = new DriverProfile();
            profile.setUser(saved);
            profile.setLicenseNumber(validatedLicense);
            profile.setOnline(true);
            profile.setCurrentLat(12.9716 + (Math.random() - 0.5) * 0.02);
            profile.setCurrentLng(77.5946 + (Math.random() - 0.5) * 0.02);
            driverProfileRepository.save(profile);
        }

        String token = jwtService.generateToken(saved.getEmail(), Map.of(
                "userId", saved.getId(),
                "role", saved.getRole().name()
        ));
        return new AuthResponse(token, toUserSummary(saved));
    }

    public AuthResponse login(LoginRequest req) {
        String email = req.email().trim().toLowerCase();
        User existing = userRepository.findByEmail(email).orElse(null);
        if (existing != null && !existing.isActive()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Your account has been suspended by an administrator.");
        }
        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(email, req.password())
        );
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Invalid credentials"));

        String token = jwtService.generateToken(user.getEmail(), Map.of(
                "userId", user.getId(),
                "role", user.getRole().name()
        ));
        return new AuthResponse(token, toUserSummary(user));
    }

    public UserSummary getCurrentUser(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "User not found"));
        return toUserSummary(user);
    }

    public UserSummary toUserSummary(User user) {
        DriverProfile dp = user.getRole() == Role.DRIVER
                ? driverProfileRepository.findByUserId(user.getId()).orElse(null)
                : null;
        return new UserSummary(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getPhone(),
                user.getRole(),
                user.getWalletBalance(),
                user.getAvatarColor(),
                dp != null ? dp.getId() : null,
                dp != null ? dp.isOnline() : null,
                dp != null ? dp.getAverageRating() : null
        );
    }
}
