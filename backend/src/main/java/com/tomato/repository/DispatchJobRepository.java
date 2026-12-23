package com.tomato.repository;

import java.util.Optional;

import com.tomato.entity.DispatchJob;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface DispatchJobRepository extends MongoRepository<DispatchJob, String>
{
    Optional<DispatchJob> findByOrderId(Long orderId);
}
