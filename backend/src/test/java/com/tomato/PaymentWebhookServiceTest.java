package com.tomato;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Optional;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tomato.config.AppProperties;
import com.tomato.dto.PaymentWebhookResponse;
import com.tomato.entity.Order;
import com.tomato.entity.Payment;
import com.tomato.entity.PaymentWebhookEvent;
import com.tomato.enums.OrderStatus;
import com.tomato.enums.PaymentStatus;
import com.tomato.exception.ApiException;
import com.tomato.payment.PaymentWebhookService;
import com.tomato.repository.OrderRepository;
import com.tomato.repository.PaymentWebhookEventRepository;
import com.tomato.service.SequenceGeneratorService;
import com.tomato.tracking.TrackingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.support.TransactionTemplate;

@ExtendWith(MockitoExtension.class)
class PaymentWebhookServiceTest
{
    private static final String SECRET = "whsec_aiopen_r2_test";

    @Mock
    private OrderRepository orderRepository;
    @Mock
    private PaymentWebhookEventRepository webhookEventRepository;
    @Mock
    private SequenceGeneratorService sequenceGenerator;
    @Mock
    private MongoTemplate mongoTemplate;
    @Mock
    private TransactionTemplate transactionTemplate;
    @Mock
    private TrackingService trackingService;

    private PaymentWebhookService service;

    @BeforeEach
    void setUp()
    {
        AppProperties props = new AppProperties();
        props.getPayment().setWebhookSecret(SECRET);
        props.getPayment().setToleranceSeconds(300L);
        props.getMongodb().setTransactionsEnabled(false);

        service = new PaymentWebhookService(
                props,
                new ObjectMapper(),
                orderRepository,
                webhookEventRepository,
                sequenceGenerator,
                mongoTemplate,
                transactionTemplate,
                trackingService
        );
    }

    private String sign(long timestamp, String rawJson)
    {
        String hex = service.computeHmacSha256Hex(SECRET, timestamp + "." + rawJson);
        return "t=" + timestamp + ",v1=" + hex;
    }

    @Test
    void validWebhookConfirmsPaymentAndAcceptsOrder()
    {
        String body = "{\"id\":\"payment_event_001\",\"type\":\"payment.succeeded\",\"data\":{\"order_id\":101,\"amount\":499}}";
        long now = Instant.now().getEpochSecond();

        Order order = new Order();
        order.setId(101L);
        order.setStatus(OrderStatus.PLACED);
        order.setPaymentStatus(PaymentStatus.PENDING);
        order.setTotalAmount(new BigDecimal("499.00"));

        Order paidButPlaced = new Order();
        paidButPlaced.setId(101L);
        paidButPlaced.setStatus(OrderStatus.PLACED);
        paidButPlaced.setPaymentStatus(PaymentStatus.SUCCEEDED);

        when(webhookEventRepository.insert(any(PaymentWebhookEvent.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        when(orderRepository.findById(101L)).thenReturn(Optional.of(order));
        when(sequenceGenerator.generateSequence("payments")).thenReturn(50L);
        when(mongoTemplate.insert(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));
        when(mongoTemplate.findAndModify(any(Query.class), any(Update.class),
                any(FindAndModifyOptions.class), eq(Order.class))).thenReturn(paidButPlaced);

        PaymentWebhookResponse response = service.processWebhook(
                body.getBytes(StandardCharsets.UTF_8),
                sign(now, body)
        );

        assertEquals("PROCESSED", response.getStatus());
        assertEquals(101L, response.getOrderId());
        assertEquals(OrderStatus.PLACED, paidButPlaced.getStatus());
        assertEquals(PaymentStatus.SUCCEEDED, paidButPlaced.getPaymentStatus());
        verify(trackingService).publishStatusUpdate(paidButPlaced, "ORDER_STATUS_UPDATE");
    }

    @Test
    void paymentFailedUpdatesPaymentStatusWithoutAcceptingOrder()
    {
        String body = "{\"id\":\"evt_fail_1\",\"type\":\"payment.failed\",\"data\":{\"order_id\":101,\"amount\":499}}";
        long now = Instant.now().getEpochSecond();

        Order order = new Order();
        order.setId(101L);
        order.setStatus(OrderStatus.PLACED);
        order.setPaymentStatus(PaymentStatus.PENDING);

        Order failed = new Order();
        failed.setId(101L);
        failed.setStatus(OrderStatus.PLACED);
        failed.setPaymentStatus(PaymentStatus.FAILED);

        when(webhookEventRepository.insert(any(PaymentWebhookEvent.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        when(orderRepository.findById(101L)).thenReturn(Optional.of(order));
        when(mongoTemplate.findAndModify(any(Query.class), any(Update.class),
                any(FindAndModifyOptions.class), eq(Order.class))).thenReturn(failed);

        PaymentWebhookResponse response = service.processWebhook(
                body.getBytes(StandardCharsets.UTF_8),
                sign(now, body)
        );

        assertEquals("FAILED", response.getStatus());
        verify(trackingService).publishStatusUpdate(failed, "ORDER_STATUS_UPDATE");
    }

    @Test
    void invalidSignatureIsRejected()
    {
        String body = "{\"id\":\"evt_1\",\"type\":\"payment.succeeded\",\"data\":{\"order_id\":101,\"amount\":499}}";
        long now = Instant.now().getEpochSecond();

        ApiException ex = assertThrows(ApiException.class, () ->
                service.processWebhook(body.getBytes(StandardCharsets.UTF_8), "t=" + now + ",v1=deadbeef"));
        assertEquals(HttpStatus.UNAUTHORIZED, ex.getStatus());
    }

    @Test
    void expiredTimestampIsRejected()
    {
        String body = "{\"id\":\"evt_old\",\"type\":\"payment.succeeded\",\"data\":{\"order_id\":101,\"amount\":499}}";
        long oldTs = Instant.now().getEpochSecond() - 600;

        ApiException ex = assertThrows(ApiException.class, () ->
                service.processWebhook(body.getBytes(StandardCharsets.UTF_8), sign(oldTs, body)));
        assertEquals(HttpStatus.UNAUTHORIZED, ex.getStatus());
    }

    @Test
    void duplicateWebhookEventIsRejected()
    {
        String body = "{\"id\":\"evt_dup\",\"type\":\"payment.succeeded\",\"data\":{\"order_id\":101,\"amount\":499}}";
        long now = Instant.now().getEpochSecond();

        when(webhookEventRepository.insert(any(PaymentWebhookEvent.class)))
                .thenThrow(new DuplicateKeyException("dup"));

        ApiException ex = assertThrows(ApiException.class, () ->
                service.processWebhook(body.getBytes(StandardCharsets.UTF_8), sign(now, body)));
        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
    }

    @Test
    void amountMismatchIsRejected()
    {
        String body = "{\"id\":\"evt_bad_amt\",\"type\":\"payment.succeeded\",\"data\":{\"order_id\":101,\"amount\":100}}";
        long now = Instant.now().getEpochSecond();

        Order order = new Order();
        order.setId(101L);
        order.setStatus(OrderStatus.PLACED);
        order.setTotalAmount(new BigDecimal("499.00"));

        when(webhookEventRepository.insert(any(PaymentWebhookEvent.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        when(orderRepository.findById(101L)).thenReturn(Optional.of(order));

        ApiException ex = assertThrows(ApiException.class, () ->
                service.processWebhook(body.getBytes(StandardCharsets.UTF_8), sign(now, body)));
        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, ex.getStatus());
    }
}
