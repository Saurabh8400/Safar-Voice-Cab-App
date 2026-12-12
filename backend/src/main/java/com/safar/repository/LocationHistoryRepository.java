package com.safar.repository;

import com.safar.model.LocationHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface LocationHistoryRepository extends JpaRepository<LocationHistory, Long> {
    List<LocationHistory> findByRideIdOrderByRecordedAtAsc(Long rideId);
}
