package com.tomato.repository;

import java.util.List;

import com.tomato.entity.Order;
import com.tomato.enums.OrderStatus;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface OrderRepository extends MongoRepository<Order, Long>
{
    List<Order> findByCustomerId(Long customerId);

    List<Order> findByRestaurantId(Long restaurantId);

    List<Order> findByRiderId(Long riderId);

    List<Order> findByRiderIdAndStatusIn(Long riderId, List<OrderStatus> statuses);
}
