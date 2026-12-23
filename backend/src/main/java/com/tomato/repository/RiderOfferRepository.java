package com.tomato.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import com.tomato.entity.RiderOffer;
import com.tomato.enums.OfferStatus;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface RiderOfferRepository extends MongoRepository<RiderOffer, Long>
{
    List<RiderOffer> findByRiderIdAndStatusAndExpiresAtAfter(Long riderId, OfferStatus status, Instant now);

    List<RiderOffer> findByOrderIdAndStatus(Long orderId, OfferStatus status);

    Optional<RiderOffer> findByIdAndRiderId(Long id, Long riderId);
}
