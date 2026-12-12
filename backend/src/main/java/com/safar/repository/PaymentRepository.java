package com.safar.repository;

import com.safar.model.Payment;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface PaymentRepository extends JpaRepository<Payment, Long> {
    Optional<Payment> findByGatewayOrderId(String gatewayOrderId);
    List<Payment> findByUserIdOrderByCreatedAtDesc(Long userId);
    Optional<Payment> findFirstByRideIdOrderByCreatedAtDesc(Long rideId);
    List<Payment> findAllByOrderByCreatedAtDesc();
}
