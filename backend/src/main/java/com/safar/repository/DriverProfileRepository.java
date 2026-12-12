package com.safar.repository;

import com.safar.model.DriverProfile;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface DriverProfileRepository extends JpaRepository<DriverProfile, Long> {
    Optional<DriverProfile> findByUserId(Long userId);
    Optional<DriverProfile> findByUserEmail(String email);
    List<DriverProfile> findByOnlineTrue();
    long countByOnlineTrue();
}
