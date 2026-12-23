package com.tomato.service;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

import com.tomato.enums.OrderStatus;

/**
 * Enforces legal order lifecycle transitions:
 * PLACED -> ACCEPTED -> READY -> PICKED_UP -> DELIVERED
 * Cancellation is allowed only before PICKED_UP.
 */
public final class OrderStateMachine
{
    private static final Map<OrderStatus, Set<OrderStatus>> ALLOWED_TRANSITIONS =
            new EnumMap<>(OrderStatus.class);

    static
    {
        ALLOWED_TRANSITIONS.put(OrderStatus.PLACED, EnumSet.of(OrderStatus.ACCEPTED, OrderStatus.CANCELLED));
        ALLOWED_TRANSITIONS.put(OrderStatus.ACCEPTED, EnumSet.of(OrderStatus.READY, OrderStatus.CANCELLED));
        ALLOWED_TRANSITIONS.put(OrderStatus.READY, EnumSet.of(OrderStatus.PICKED_UP, OrderStatus.CANCELLED));
        ALLOWED_TRANSITIONS.put(OrderStatus.PICKED_UP, EnumSet.of(OrderStatus.DELIVERED));
        ALLOWED_TRANSITIONS.put(OrderStatus.DELIVERED, EnumSet.noneOf(OrderStatus.class));
        ALLOWED_TRANSITIONS.put(OrderStatus.CANCELLED, EnumSet.noneOf(OrderStatus.class));
    }

    private OrderStateMachine()
    {
    }

    public static boolean canTransition(OrderStatus from, OrderStatus to)
    {
        if (from == null || to == null)
        {
            return false;
        }
        return ALLOWED_TRANSITIONS.getOrDefault(from, EnumSet.noneOf(OrderStatus.class)).contains(to);
    }

    public static boolean isCancellable(OrderStatus status)
    {
        return status == OrderStatus.PLACED
                || status == OrderStatus.ACCEPTED
                || status == OrderStatus.READY;
    }
}
