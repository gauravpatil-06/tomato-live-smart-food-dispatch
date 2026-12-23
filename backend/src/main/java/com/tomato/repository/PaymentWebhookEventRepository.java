package com.tomato.repository;

import com.tomato.entity.PaymentWebhookEvent;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface PaymentWebhookEventRepository extends MongoRepository<PaymentWebhookEvent, String>
{
}
