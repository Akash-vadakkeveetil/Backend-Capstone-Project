package com.bookworm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bookworm.config.AppProperties;
import com.bookworm.domain.CustomerOrder;
import com.bookworm.domain.OrderItem;
import com.bookworm.domain.Payment;
import com.bookworm.dto.Dtos.PaymentRequest;
import com.bookworm.dto.Dtos.PaymentResult;
import com.bookworm.exception.ApiException;
import com.bookworm.repository.BookRepository;
import com.bookworm.repository.CartItemRepository;
import com.bookworm.repository.GiftPointsLedgerRepository;
import com.bookworm.repository.OrderRepository;
import com.bookworm.repository.PaymentRepository;
import com.bookworm.repository.ShipmentRepository;
import com.bookworm.repository.UserRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    private static final long USER = 7L;
    private static final String VALID_VISA_TEST_NUMBER = "4111111111111111";

    @Mock OrderRepository orders;
    @Mock PaymentRepository payments;
    @Mock ShipmentRepository shipments;
    @Mock BookRepository books;
    @Mock UserRepository users;
    @Mock CartItemRepository cart;
    @Mock GiftPointsLedgerRepository ledger;
    @Mock OrderService orderService;

    private PaymentService service;

    @BeforeEach
    void setUp() {
        AppProperties props = new AppProperties(
                new AppProperties.Security("x".repeat(40), 60),
                new AppProperties.Order(48, new BigDecimal("0.10"), new BigDecimal("500"), new BigDecimal("40")),
                new AppProperties.GiftPoints(new BigDecimal("1.00"), new BigDecimal("0.01")),
                new AppProperties.Shipping(5));
        Clock clock = Clock.fixed(Instant.parse("2026-12-04T10:00:00Z"), ZoneOffset.UTC);
        service = new PaymentService(orders, payments, shipments, books, users, cart, ledger, orderService, props,
                clock);
    }

    private CustomerOrder pendingOrder() {
        CustomerOrder o = new CustomerOrder();
        o.setId(1L);
        o.setUserId(USER);
        o.setStatus(CustomerOrder.Status.PENDING_PAYMENT);
        o.setTotal(new BigDecimal("500.00"));
        OrderItem i = new OrderItem();
        i.setOrder(o);
        i.setBookId(3L);
        i.setTitle("Book 3");
        i.setUnitPrice(new BigDecimal("250"));
        i.setQuantity(2);
        o.getItems().add(i);
        return o;
    }

    private static PaymentRequest card(String number, String expiry) {
        return new PaymentRequest("CREDIT_CARD", number, "Test User", "123", expiry, null);
    }

    @Test
    void pay_rejectsCardFailingLuhnCheck_andChangesNothing() {
        when(orders.findForUpdate(1L, USER)).thenReturn(Optional.of(pendingOrder()));

        assertThatThrownBy(() -> service.pay(USER, 1L, card("1234567890123456", "12/2030")))
                .isInstanceOf(ApiException.class)
                .hasFieldOrPropertyWithValue("code", "INVALID_CARD");
        verify(books, never()).decrementStock(any(), org.mockito.ArgumentMatchers.anyInt());
        verify(payments, never()).save(any());
    }

    @Test
    void pay_rejectsExpiredCard() {
        when(orders.findForUpdate(1L, USER)).thenReturn(Optional.of(pendingOrder()));

        assertThatThrownBy(() -> service.pay(USER, 1L, card(VALID_VISA_TEST_NUMBER, "01/2020")))
                .isInstanceOf(ApiException.class)
                .hasFieldOrPropertyWithValue("code", "CARD_EXPIRED");
    }

    @Test
    void pay_rejectsMissingCardFields() {
        when(orders.findForUpdate(1L, USER)).thenReturn(Optional.of(pendingOrder()));

        assertThatThrownBy(() -> service.pay(USER, 1L,
                new PaymentRequest("DEBIT_CARD", null, null, null, null, null)))
                .isInstanceOf(ApiException.class)
                .hasFieldOrPropertyWithValue("code", "INVALID_CARD");
    }

    @Test
    void pay_rejectsInvalidUpiId() {
        when(orders.findForUpdate(1L, USER)).thenReturn(Optional.of(pendingOrder()));

        assertThatThrownBy(() -> service.pay(USER, 1L,
                new PaymentRequest("UPI", null, null, null, null, "not-a-upi-id")))
                .isInstanceOf(ApiException.class)
                .hasFieldOrPropertyWithValue("code", "INVALID_UPI");
    }

    @Test
    void pay_rejectsUnknownMethod() {
        when(orders.findForUpdate(1L, USER)).thenReturn(Optional.of(pendingOrder()));

        assertThatThrownBy(() -> service.pay(USER, 1L,
                new PaymentRequest("BITCOIN", null, null, null, null, null)))
                .isInstanceOf(ApiException.class)
                .hasFieldOrPropertyWithValue("code", "INVALID_PAYMENT_METHOD");
    }

    @Test
    void pay_rejectsOrderThatIsNotPendingPayment() {
        CustomerOrder o = pendingOrder();
        o.setStatus(CustomerOrder.Status.CONFIRMED);
        when(orders.findForUpdate(1L, USER)).thenReturn(Optional.of(o));

        assertThatThrownBy(() -> service.pay(USER, 1L, card(VALID_VISA_TEST_NUMBER, "12/2030")))
                .isInstanceOf(ApiException.class)
                .hasFieldOrPropertyWithValue("code", "ORDER_NOT_PAYABLE");
    }

    @Test
    void pay_failsWhenStockRunsOut() {
        when(orders.findForUpdate(1L, USER)).thenReturn(Optional.of(pendingOrder()));
        when(books.decrementStock(3L, 2)).thenReturn(0);

        assertThatThrownBy(() -> service.pay(USER, 1L, card(VALID_VISA_TEST_NUMBER, "12/2030")))
                .isInstanceOf(ApiException.class)
                .hasFieldOrPropertyWithValue("code", "INSUFFICIENT_STOCK");
        verify(payments, never()).save(any());
    }

    @Test
    void pay_success_confirmsOrder_masksCard_earnsPoints_andClearsCart() {
        CustomerOrder o = pendingOrder();
        when(orders.findForUpdate(1L, USER)).thenReturn(Optional.of(o));
        when(books.decrementStock(3L, 2)).thenReturn(1);
        when(payments.save(any(Payment.class))).thenAnswer(inv -> {
            Payment p = inv.getArgument(0);
            p.setId(11L);
            return p;
        });

        PaymentResult r = service.pay(USER, 1L, card("4111 1111 1111 1111", "12/2030"));

        assertThat(r.status()).isEqualTo("SUCCESS");
        assertThat(r.maskedInstrument()).isEqualTo("XXXX-XXXX-XXXX-1111");
        assertThat(r.transactionRef()).startsWith("TXN-");
        assertThat(o.getStatus()).isEqualTo(CustomerOrder.Status.CONFIRMED);
        assertThat(o.getConfirmedAt()).isEqualTo(Instant.parse("2026-12-04T10:00:00Z"));
        verify(users).addPoints(USER, 5); // 1% of 500.00
        verify(shipments).save(any());
        verify(cart).deleteAllByUserId(USER);
        assertThat(r.maskedInstrument()).doesNotContain("4111 1111");
    }
}
