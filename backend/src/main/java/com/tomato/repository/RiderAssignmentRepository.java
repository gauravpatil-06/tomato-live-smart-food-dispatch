package com.tomato.repository;

import java.util.List;
import java.util.Optional;

import com.tomato.entity.RiderAssignment;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface RiderAssignmentRepository extends MongoRepository<RiderAssignment, Long>
{
    Optional<RiderAssignment> findByOrderIdAndActiveTrue(Long orderId);

    List<RiderAssignment> findByRiderIdAndActiveTrue(Long riderId);

    long countByRiderIdAndActiveTrue(Long riderId);
}
