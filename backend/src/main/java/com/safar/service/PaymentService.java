package com.safar.service;

import com.safar.dto.PaymentDtos.*;
import com.safar.dto.ValidationPatterns;
import com.safar.exception.ApiException;
import com.safar.model.Payment;
import com.safar.model.Ride;
import com.safar.model.User;
import com.safar.model.WalletTransaction;
import com.safar.model.enums.PaymentMethod;
import com.safar.model.enums.PaymentStatus;
import com.safar.model.enums.WalletTxType;
import com.safar.repository.PaymentRepository;
import com.safar.repository.RideRepository;
import com.safar.repository.UserRepository;
import com.safar.repository.WalletTransactionRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

@Service
public class PaymentService {

    private final PaymentRepository paymentRepository;
    private final UserRepository userRepository;
    private final RideRepository rideRepository;
    private final WalletTransactionRepository walletTransactionRepository;

    public PaymentService(
            PaymentRepository paymentRepository,
            UserRepository userRepository,
            RideRepository rideRepository,
            WalletTransactionRepository walletTransactionRepository) {
        this.paymentRepository = paymentRepository;
        this.userRepository = userRepository;
        this.rideRepository = rideRepository;
        this.walletTransactionRepository = walletTransactionRepository;
    }

    @Transactional
    public PaymentResponse createOrder(CreateOrderRequest req, String userEmail) {
        User user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "User not found"));

        Ride ride = null;
        BigDecimal amount = req.amount();
        if (req.rideId() != null) {
            ride = rideRepository.findById(req.rideId())
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Ride not found"));
            if (!ride.getCustomer().getId().equals(user.getId())) {
                throw new ApiException(HttpStatus.FORBIDDEN, "You can only pay for your own ride");
            }
            amount = ride.getFinalFare();
        }
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Payment amount must be positive");
        }

        Payment payment = new Payment();
        payment.setRide(ride);
        payment.setUser(user);
        payment.setAmount(amount);
        payment.setMethod(req.method());
        payment.setStatus(PaymentStatus.PENDING);
        payment.setGatewayOrderId("safar_order_" + UUID.randomUUID().toString().replace("-", "").substring(0, 14));
        payment.setPurpose(req.purpose() != null && !req.purpose().isBlank()
                ? req.purpose()
                : (ride != null ? "RIDE_FARE" : "WALLET_TOPUP"));

        return toPaymentResponse(paymentRepository.save(payment));
    }

    @Transactional
    public PaymentResponse verifyAndCapture(VerifyPaymentRequest req, String userEmail) {
        User user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "User not found"));

        Payment payment = paymentRepository.findByGatewayOrderId(req.gatewayOrderId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Gateway order not found"));

        if (!payment.getUser().getId().equals(user.getId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Order does not belong to current user");
        }
        if (payment.getStatus() == PaymentStatus.SUCCESS) {
            return toPaymentResponse(payment);
        }

        if (req.simulateFailure()) {
            payment.setStatus(PaymentStatus.FAILED);
            payment.setFailureReason("Declined by payment gateway / insufficient bank authorization");
            payment.setUpdatedAt(Instant.now());
            return toPaymentResponse(paymentRepository.save(payment));
        }

        if (payment.getMethod() == PaymentMethod.WALLET) {
            debitWallet(user, payment.getAmount(),
                    payment.getRide() != null ? "Ride #" + payment.getRide().getId() + " fare payment" : "Gateway debit",
                    payment.getGatewayOrderId());
        } else if (payment.getMethod() == PaymentMethod.UPI) {
            if (req.upiId() == null || !ValidationPatterns.UPI_PATTERN.matcher(req.upiId().trim()).matches()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Please enter a valid UPI ID (e.g. name@okicici)");
            }
        } else if (payment.getMethod() == PaymentMethod.CARD) {
            if (req.cardLast4() == null || !req.cardLast4().trim().matches("^\\d{4}$")) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Please provide valid 16-digit card details");
            }
        }

        String payId = "safar_pay_" + UUID.randomUUID().toString().replace("-", "").substring(0, 14);
        payment.setGatewayPaymentId(payId);
        payment.setGatewaySignature(generateSignature(payment.getGatewayOrderId(), payId));
        payment.setStatus(PaymentStatus.SUCCESS);
        payment.setFailureReason(null);
        payment.setUpdatedAt(Instant.now());
        Payment saved = paymentRepository.save(payment);

        if (saved.getRide() != null) {
            Ride ride = saved.getRide();
            ride.setPaymentMethod(saved.getMethod());
            ride.setPaymentStatus(PaymentStatus.SUCCESS);
            rideRepository.save(ride);
        }

        return toPaymentResponse(saved);
    }

    @Transactional
    public WalletResponse topUpWallet(WalletTopupRequest req, String userEmail) {
        if (req.method() == PaymentMethod.WALLET || req.method() == PaymentMethod.CASH) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Wallet top-up requires UPI or CARD");
        }
        User user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "User not found"));

        Payment order = new Payment();
        order.setUser(user);
        order.setAmount(req.amount());
        order.setMethod(req.method());
        order.setPurpose("WALLET_TOPUP");
        order.setGatewayOrderId("safar_order_" + UUID.randomUUID().toString().replace("-", "").substring(0, 14));
        String payId = "safar_pay_" + UUID.randomUUID().toString().replace("-", "").substring(0, 14);
        order.setGatewayPaymentId(payId);
        order.setGatewaySignature(generateSignature(order.getGatewayOrderId(), payId));
        order.setStatus(PaymentStatus.SUCCESS);
        paymentRepository.save(order);

        creditWallet(user, req.amount(), "Wallet top-up via " + req.method(), payId);
        return getWallet(userEmail);
    }

    @Transactional
    public void processRideWalletPayment(Ride ride) {
        User customer = ride.getCustomer();
        debitWallet(customer, ride.getFinalFare(), "Ride #" + ride.getId() + " payment", "RIDE-" + ride.getId());

        Payment payment = new Payment();
        payment.setRide(ride);
        payment.setUser(customer);
        payment.setAmount(ride.getFinalFare());
        payment.setMethod(PaymentMethod.WALLET);
        payment.setStatus(PaymentStatus.SUCCESS);
        payment.setPurpose("RIDE_FARE");
        payment.setGatewayOrderId("safar_order_" + UUID.randomUUID().toString().replace("-", "").substring(0, 14));
        payment.setGatewayPaymentId("safar_pay_" + UUID.randomUUID().toString().replace("-", "").substring(0, 14));
        payment.setGatewaySignature(generateSignature(payment.getGatewayOrderId(), payment.getGatewayPaymentId()));
        paymentRepository.save(payment);

        ride.setPaymentStatus(PaymentStatus.SUCCESS);
    }

    @Transactional
    public void recordCashPaymentOnCompletion(Ride ride) {
        if (ride.getPaymentStatus() == PaymentStatus.SUCCESS) return;
        Payment payment = new Payment();
        payment.setRide(ride);
        payment.setUser(ride.getCustomer());
        payment.setAmount(ride.getFinalFare());
        payment.setMethod(ride.getPaymentMethod());
        payment.setStatus(PaymentStatus.SUCCESS);
        payment.setPurpose("RIDE_FARE");
        payment.setGatewayOrderId("safar_cash_" + UUID.randomUUID().toString().replace("-", "").substring(0, 14));
        payment.setGatewayPaymentId("cash_settled_" + ride.getId());
        payment.setGatewaySignature("CASH_CONFIRMED");
        paymentRepository.save(payment);
        ride.setPaymentStatus(PaymentStatus.SUCCESS);
    }

    @Transactional
    public void refundRideIfPaid(Ride ride) {
        if (ride.getPaymentStatus() != PaymentStatus.SUCCESS) return;
        creditWallet(ride.getCustomer(), ride.getFinalFare(),
                "Refund for cancelled Ride #" + ride.getId(), "REFUND-" + ride.getId());
        paymentRepository.findFirstByRideIdOrderByCreatedAtDesc(ride.getId()).ifPresent(p -> {
            p.setStatus(PaymentStatus.REFUNDED);
            p.setUpdatedAt(Instant.now());
            paymentRepository.save(p);
        });
        ride.setPaymentStatus(PaymentStatus.REFUNDED);
    }

    public WalletResponse getWallet(String userEmail) {
        User user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "User not found"));
        List<WalletTransactionResponse> txs = walletTransactionRepository
                .findByUserIdOrderByCreatedAtDesc(user.getId())
                .stream()
                .map(t -> new WalletTransactionResponse(
                        t.getId(), t.getAmount(), t.getType(), t.getDescription(), t.getReferenceId(), t.getCreatedAt()
                ))
                .toList();
        return new WalletResponse(user.getWalletBalance(), txs);
    }

    public List<PaymentResponse> getPaymentHistory(String userEmail) {
        User user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "User not found"));
        return paymentRepository.findByUserIdOrderByCreatedAtDesc(user.getId())
                .stream()
                .map(this::toPaymentResponse)
                .toList();
    }

    private void debitWallet(User user, BigDecimal amount, String desc, String ref) {
        if (user.getWalletBalance().compareTo(amount) < 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Insufficient wallet balance (₹" + user.getWalletBalance() + "). Please top up or select UPI/Card/Cash.");
        }
        user.setWalletBalance(user.getWalletBalance().subtract(amount));
        userRepository.save(user);

        WalletTransaction tx = new WalletTransaction();
        tx.setUser(user);
        tx.setAmount(amount);
        tx.setType(WalletTxType.DEBIT);
        tx.setDescription(desc);
        tx.setReferenceId(ref);
        walletTransactionRepository.save(tx);
    }

    private void creditWallet(User user, BigDecimal amount, String desc, String ref) {
        user.setWalletBalance(user.getWalletBalance().add(amount));
        userRepository.save(user);

        WalletTransaction tx = new WalletTransaction();
        tx.setUser(user);
        tx.setAmount(amount);
        tx.setType(WalletTxType.CREDIT);
        tx.setDescription(desc);
        tx.setReferenceId(ref);
        walletTransactionRepository.save(tx);
    }

    private String generateSignature(String orderId, String paymentId) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest((orderId + "|" + paymentId + "|SafarSecret").getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash).substring(0, 32);
        } catch (Exception e) {
            return "sig_" + UUID.randomUUID().toString().replace("-", "").substring(0, 20);
        }
    }

    public PaymentResponse toPaymentResponse(Payment p) {
        return new PaymentResponse(
                p.getId(),
                p.getRide() != null ? p.getRide().getId() : null,
                p.getUser().getId(),
                p.getAmount(),
                p.getMethod(),
                p.getStatus(),
                p.getGatewayOrderId(),
                p.getGatewayPaymentId(),
                p.getGatewaySignature(),
                p.getPurpose(),
                p.getFailureReason(),
                p.getCreatedAt()
        );
    }
}
