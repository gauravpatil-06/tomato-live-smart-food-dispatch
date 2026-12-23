package com.tomato.repository;

import java.util.Optional;

import com.tomato.entity.Payment;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface PaymentRepository extends MongoRepository<Payment, Long>
{
    Optional<Payment> findByOrderId(Long orderId);
}
