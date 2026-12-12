package com.safar.repository;

import com.safar.model.Ride;
import com.safar.model.enums.RideStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;

public interface RideRepository extends JpaRepository<Ride, Long> {
    List<Ride> findByCustomerIdOrderByRequestedAtDesc(Long customerId);
    List<Ride> findByDriverIdOrderByRequestedAtDesc(Long driverId);
    List<Ride> findByStatusOrderByRequestedAtDesc(RideStatus status);
    List<Ride> findByStatusInOrderByRequestedAtDesc(Collection<RideStatus> statuses);
    List<Ride> findAllByOrderByRequestedAtDesc();
    boolean existsByCabIdAndStatusIn(Long cabId, Collection<RideStatus> statuses);
    long countByStatus(RideStatus status);
    long countByStatusIn(Collection<RideStatus> statuses);
}
