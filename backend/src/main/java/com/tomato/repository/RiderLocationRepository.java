package com.tomato.repository;

import java.time.Instant;
import java.util.List;

import com.tomato.entity.RiderLocation;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface RiderLocationRepository extends MongoRepository<RiderLocation, Long>
{
    List<RiderLocation> findByOnlineTrueAndUpdatedAtAfter(Instant cutoff);
}
