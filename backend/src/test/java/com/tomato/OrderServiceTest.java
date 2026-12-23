package com.tomato;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import com.tomato.dispatch.DispatchService;
import com.tomato.dto.CreateOrderRequest;
import com.tomato.dto.OrderItemDto;
import com.tomato.dto.UpdateOrderStatusRequest;
import com.tomato.entity.IdempotencyRecord;
import com.tomato.entity.Order;
import com.tomato.entity.User;
import com.tomato.enums.OrderStatus;
import com.tomato.enums.PaymentStatus;
import com.tomato.enums.UserRole;
import com.tomato.exception.ApiException;
import com.tomato.repository.IdempotencyRecordRepository;
import com.tomato.repository.OrderRepository;
import com.tomato.repository.UserRepository;
import com.tomato.security.AuthenticatedUser;
import com.tomato.service.OrderService;
import com.tomato.service.OrderStateMachine;
import com.tomato.service.SequenceGeneratorService;
import com.tomato.tracking.TrackingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest
{
    @Mock
    private OrderRepository orderRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private IdempotencyRecordRepository idempotencyRecordRepository;
    @Mock
    private SequenceGeneratorService sequenceGenerator;
    @Mock
    private MongoTemplate mongoTemplate;
    @Mock
    private DispatchService dispatchService;
    @Mock
    private TrackingService trackingService;

    private OrderService orderService;

    @BeforeEach
    void setUp()
    {
        orderService = new OrderService(
                orderRepository,
                userRepository,
                idempotencyRecordRepository,
                sequenceGenerator,
                mongoTemplate,
                dispatchService,
                trackingService
        );
    }

    @Test
    void stateMachineAllowsOnlyLegalTransitions()
    {
        assertTrue(OrderStateMachine.canTransition(OrderStatus.PLACED, OrderStatus.ACCEPTED));
        assertTrue(OrderStateMachine.canTransition(OrderStatus.ACCEPTED, OrderStatus.READY));
        assertTrue(OrderStateMachine.canTransition(OrderStatus.READY, OrderStatus.PICKED_UP));
        assertTrue(OrderStateMachine.canTransition(OrderStatus.PICKED_UP, OrderStatus.DELIVERED));
        assertTrue(OrderStateMachine.canTransition(OrderStatus.PLACED, OrderStatus.CANCELLED));
        assertTrue(OrderStateMachine.canTransition(OrderStatus.ACCEPTED, OrderStatus.CANCELLED));
        assertTrue(OrderStateMachine.canTransition(OrderStatus.READY, OrderStatus.CANCELLED));

        assertFalse(OrderStateMachine.canTransition(OrderStatus.PLACED, OrderStatus.DELIVERED));
        assertFalse(OrderStateMachine.canTransition(OrderStatus.READY, OrderStatus.ACCEPTED));
        assertFalse(OrderStateMachine.canTransition(OrderStatus.PICKED_UP, OrderStatus.CANCELLED));
        assertFalse(OrderStateMachine.canTransition(OrderStatus.DELIVERED, OrderStatus.CANCELLED));
        assertFalse(OrderStateMachine.canTransition(OrderStatus.CANCELLED, OrderStatus.ACCEPTED));
    }

    @Test
    void createOrderReturnsExistingOrderForDuplicateIdempotencyKey()
    {
        AuthenticatedUser customer = new AuthenticatedUser(3L, "c@test.com", UserRole.CUSTOMER);
        IdempotencyRecord record = new IdempotencyRecord();
        record.setUserId(3L);
        record.setIdempotencyKey("idem-123");
        record.setOrderId(101L);

        Order existing = new Order();
        existing.setId(101L);
        existing.setCustomerId(3L);
        existing.setRestaurantId(2L);
        existing.setStatus(OrderStatus.PLACED);
        existing.setPaymentStatus(PaymentStatus.PENDING);
        existing.setTotalAmount(new BigDecimal("499.00"));
        existing.setItems(List.of());

        when(idempotencyRecordRepository.findByUserIdAndIdempotencyKey(3L, "idem-123"))
                .thenReturn(Optional.of(record));
        when(orderRepository.findById(101L)).thenReturn(Optional.of(existing));

        CreateOrderRequest request = new CreateOrderRequest();
        request.setRestaurantId(2L);
        request.setItems(List.of(new OrderItemDto("Paneer Roll", 1, new BigDecimal("499"))));

        OrderService.CreateOrderResult result = orderService.createOrder(request, "idem-123", customer);

        assertTrue(result.duplicate());
        assertEquals(101L, result.order().getId());
        verify(orderRepository, never()).save(any(Order.class));
    }

    @Test
    void createOrderComputesTotalAndSavesIdempotencyRecord()
    {
        AuthenticatedUser customer = new AuthenticatedUser(3L, "c@test.com", UserRole.CUSTOMER);
        User restaurant = new User();
        restaurant.setId(2L);
        restaurant.setRole(UserRole.RESTAURANT);

        when(idempotencyRecordRepository.findByUserIdAndIdempotencyKey(3L, "new-key"))
                .thenReturn(Optional.empty());
        when(userRepository.findById(2L)).thenReturn(Optional.of(restaurant));
        when(sequenceGenerator.generateSequence("orders")).thenReturn(105L);
        when(idempotencyRecordRepository.insert(any(IdempotencyRecord.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));

        CreateOrderRequest request = new CreateOrderRequest();
        request.setRestaurantId(2L);
        request.setItems(List.of(
                new OrderItemDto("Burger", 2, new BigDecimal("150.50")),
                new OrderItemDto("Fries", 1, new BigDecimal("99.00"))
        ));

        OrderService.CreateOrderResult result = orderService.createOrder(request, "new-key", customer);

        assertFalse(result.duplicate());
        assertEquals(105L, result.order().getId());
        assertEquals(new BigDecimal("400.00"), result.order().getTotalAmount());
        assertEquals(OrderStatus.PLACED, result.order().getStatus());
        assertEquals(PaymentStatus.PENDING, result.order().getPaymentStatus());
    }

    @Test
    void acceptTransitionRequiresConfirmedPayment()
    {
        Order order = new Order();
        order.setId(101L);
        order.setCustomerId(3L);
        order.setRestaurantId(2L);
        order.setStatus(OrderStatus.PLACED);
        order.setPaymentStatus(PaymentStatus.PENDING);

        when(orderRepository.findById(101L)).thenReturn(Optional.of(order));
        UpdateOrderStatusRequest req = new UpdateOrderStatusRequest();
        req.setStatus(OrderStatus.ACCEPTED);
        AuthenticatedUser restaurant = new AuthenticatedUser(2L, "r@test.com", UserRole.RESTAURANT);

        ApiException ex = assertThrows(ApiException.class, () -> orderService.updateStatus(101L, req, restaurant));
        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, ex.getStatus());
    }

    @Test
    void readyTransitionEnqueuesAsyncDispatch()
    {
        Order order = new Order();
        order.setId(101L);
        order.setCustomerId(3L);
        order.setRestaurantId(2L);
        order.setStatus(OrderStatus.ACCEPTED);
        order.setPaymentStatus(PaymentStatus.SUCCEEDED);

        Order updated = new Order();
        updated.setId(101L);
        updated.setCustomerId(3L);
        updated.setRestaurantId(2L);
        updated.setStatus(OrderStatus.READY);
        updated.setPaymentStatus(PaymentStatus.SUCCEEDED);
        updated.setItems(List.of());
        updated.setReadyAt(Instant.now());

        when(orderRepository.findById(101L)).thenReturn(Optional.of(order));
        when(mongoTemplate.findAndModify(any(Query.class), any(Update.class),
                any(FindAndModifyOptions.class), eq(Order.class))).thenReturn(updated);

        UpdateOrderStatusRequest req = new UpdateOrderStatusRequest();
        req.setStatus(OrderStatus.READY);
        AuthenticatedUser restaurant = new AuthenticatedUser(2L, "r@test.com", UserRole.RESTAURANT);

        orderService.updateStatus(101L, req, restaurant);

        verify(dispatchService).enqueueDispatch(101L);
        verify(trackingService).publishOrderEvent(eq(updated), eq("ORDER_STATUS_UPDATE"), any(), eq("PENDING"), any());
    }

    @Test
    void readyTransitionRequiresConfirmedPayment()
    {
        Order order = new Order();
        order.setId(102L);
        order.setCustomerId(3L);
        order.setRestaurantId(2L);
        order.setStatus(OrderStatus.ACCEPTED);
        order.setPaymentStatus(PaymentStatus.FAILED);

        when(orderRepository.findById(102L)).thenReturn(Optional.of(order));
        UpdateOrderStatusRequest req = new UpdateOrderStatusRequest();
        req.setStatus(OrderStatus.READY);
        AuthenticatedUser restaurant = new AuthenticatedUser(2L, "r@test.com", UserRole.RESTAURANT);

        ApiException ex = assertThrows(ApiException.class, () -> orderService.updateStatus(102L, req, restaurant));
        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, ex.getStatus());
    }

    @Test
    void restaurantRejectCancelsDispatch()
    {
        Order order = new Order();
        order.setId(103L);
        order.setCustomerId(3L);
        order.setRestaurantId(2L);
        order.setStatus(OrderStatus.PLACED);
        order.setPaymentStatus(PaymentStatus.SUCCEEDED);

        Order cancelled = new Order();
        cancelled.setId(103L);
        cancelled.setCustomerId(3L);
        cancelled.setRestaurantId(2L);
        cancelled.setStatus(OrderStatus.CANCELLED);
        cancelled.setItems(List.of());

        when(orderRepository.findById(103L)).thenReturn(Optional.of(order));
        when(mongoTemplate.findAndModify(any(Query.class), any(Update.class),
                any(FindAndModifyOptions.class), eq(Order.class))).thenReturn(cancelled);

        UpdateOrderStatusRequest req = new UpdateOrderStatusRequest();
        req.setStatus(OrderStatus.CANCELLED);
        req.setReason("Out of stock");
        AuthenticatedUser restaurant = new AuthenticatedUser(2L, "r@test.com", UserRole.RESTAURANT);

        orderService.updateStatus(103L, req, restaurant);

        verify(dispatchService).cancelDispatchForOrder(103L);
        verify(dispatchService).releaseAssignmentForOrder(103L, "CANCELLED");
    }

    @Test
    void illegalTransitionThrowsConflict()
    {
        Order order = new Order();
        order.setId(101L);
        order.setStatus(OrderStatus.PICKED_UP);

        when(orderRepository.findById(101L)).thenReturn(Optional.of(order));
        UpdateOrderStatusRequest req = new UpdateOrderStatusRequest();
        req.setStatus(OrderStatus.CANCELLED);
        AuthenticatedUser customer = new AuthenticatedUser(3L, "c@test.com", UserRole.CUSTOMER);

        ApiException ex = assertThrows(ApiException.class, () -> orderService.updateStatus(101L, req, customer));
        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
    }
}
