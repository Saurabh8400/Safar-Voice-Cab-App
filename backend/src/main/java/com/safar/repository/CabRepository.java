package com.safar.repository;

import com.safar.model.Cab;
import com.safar.model.enums.CabCategory;
import com.safar.model.enums.CabStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface CabRepository extends JpaRepository<Cab, Long> {
    boolean existsByPlateNumberIgnoreCase(String plateNumber);
    List<Cab> findByStatus(CabStatus status);
    List<Cab> findByStatusAndCategory(CabStatus status, CabCategory category);
    List<Cab> findByDriverId(Long driverId);
    Optional<Cab> findFirstByDriverIdAndStatus(Long driverId, CabStatus status);
    long countByStatus(CabStatus status);
}
