package com.bookworm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bookworm.config.AppProperties;
import com.bookworm.domain.Author;
import com.bookworm.domain.Book;
import com.bookworm.domain.CartItem;
import com.bookworm.domain.Coupon;
import com.bookworm.domain.CustomerOrder;
import com.bookworm.domain.OrderItem;
import com.bookworm.dto.Dtos.OrderDto;
import com.bookworm.dto.Dtos.QuoteRequest;
import com.bookworm.dto.Dtos.Totals;
import com.bookworm.exception.ApiException;
import com.bookworm.repository.BookRepository;
import com.bookworm.repository.CartItemRepository;
import com.bookworm.repository.CouponRepository;
import com.bookworm.repository.GiftPointsLedgerRepository;
import com.bookworm.repository.OrderRepository;
import com.bookworm.repository.PaymentRepository;
import com.bookworm.repository.ShipmentRepository;
import com.bookworm.repository.UserRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-04T10:00:00Z");
    private static final long USER = 7L;

    @Mock OrderRepository orders;
    @Mock CartItemRepository cart;
    @Mock CartService cartService;
    @Mock AddressService addressService;
    @Mock CouponRepository coupons;
    @Mock UserRepository users;
    @Mock BookRepository books;
    @Mock PaymentRepository payments;
    @Mock ShipmentRepository shipments;
    @Mock GiftPointsLedgerRepository ledger;

    private OrderService service;

    @BeforeEach
    void setUp() {
        AppProperties props = new AppProperties(
                new AppProperties.Security("x".repeat(40), 60),
                new AppProperties.Order(48, new BigDecimal("0.10"), new BigDecimal("500"), new BigDecimal("40")),
                new AppProperties.GiftPoints(new BigDecimal("1.00"), new BigDecimal("0.01")),
                new AppProperties.Shipping(5));
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        service = new OrderService(orders, cart, cartService, addressService, coupons, users, books, payments,
                shipments, ledger, props, clock);
    }

    private static CartItem line(long bookId, String price, int qty) {
        Book b = new Book();
        b.setId(bookId);
        b.setTitle("Book " + bookId);
        b.setPrice(new BigDecimal(price));
        b.setStock(100);
        b.setAuthor(new Author());
        CartItem c = new CartItem();
        c.setUserId(USER);
        c.setBook(b);
        c.setQuantity(qty);
        return c;
    }

    private static Coupon coupon(String code, Coupon.DiscountType type, String value) {
        Coupon c = new Coupon();
        c.setCode(code);
        c.setDiscountType(type);
        c.setDiscountValue(new BigDecimal(value));
        c.setActive(true);
        return c;
    }

    // ---------- pricing ----------

    @Test
    void quote_addsTaxAndDeliveryChargeBelowFreeThreshold() {
        when(cart.findByUserIdOrderByIdAsc(USER)).thenReturn(List.of(line(1, "200.00", 2)));

        Totals t = service.quote(USER, new QuoteRequest(null, null));

        assertThat(t.price()).isEqualByComparingTo("400.00");
        assertThat(t.tax()).isEqualByComparingTo("40.00");
        assertThat(t.deliveryCharge()).isEqualByComparingTo("40.00");
        assertThat(t.total()).isEqualByComparingTo("480.00");
    }

    @Test
    void quote_deliveryIsFreeAtOrAboveThreshold() {
        when(cart.findByUserIdOrderByIdAsc(USER)).thenReturn(List.of(line(1, "500.00", 1)));

        Totals t = service.quote(USER, new QuoteRequest(null, null));

        assertThat(t.deliveryCharge()).isEqualByComparingTo("0.00");
        assertThat(t.total()).isEqualByComparingTo("550.00");
    }

    @Test
    void quote_appliesFlatCoupon() {
        when(cart.findByUserIdOrderByIdAsc(USER)).thenReturn(List.of(line(1, "500.00", 1)));
        when(coupons.findById("SAVE100")).thenReturn(Optional.of(coupon("SAVE100", Coupon.DiscountType.FLAT, "100")));

        Totals t = service.quote(USER, new QuoteRequest("save100", null));

        assertThat(t.couponDiscount()).isEqualByComparingTo("100.00");
        assertThat(t.total()).isEqualByComparingTo("450.00");
    }

    @Test
    void quote_appliesPercentCoupon() {
        when(cart.findByUserIdOrderByIdAsc(USER)).thenReturn(List.of(line(1, "500.00", 1)));
        when(coupons.findById("WELCOME10"))
                .thenReturn(Optional.of(coupon("WELCOME10", Coupon.DiscountType.PERCENT, "10")));

        Totals t = service.quote(USER, new QuoteRequest("WELCOME10", null));

        assertThat(t.couponDiscount()).isEqualByComparingTo("50.00");
    }

    @Test
    void quote_flatCouponNeverExceedsSubtotal() {
        when(cart.findByUserIdOrderByIdAsc(USER)).thenReturn(List.of(line(1, "60.00", 1)));
        when(coupons.findById("SAVE100")).thenReturn(Optional.of(coupon("SAVE100", Coupon.DiscountType.FLAT, "100")));

        Totals t = service.quote(USER, new QuoteRequest("SAVE100", null));

        assertThat(t.couponDiscount()).isEqualByComparingTo("60.00");
        assertThat(t.total()).isGreaterThanOrEqualTo(BigDecimal.ZERO);
    }

    @Test
    void quote_rejectsUnknownCoupon() {
        when(cart.findByUserIdOrderByIdAsc(USER)).thenReturn(List.of(line(1, "100.00", 1)));
        when(coupons.findById("NOPE")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.quote(USER, new QuoteRequest("NOPE", null)))
                .isInstanceOf(ApiException.class)
                .hasFieldOrPropertyWithValue("code", "INVALID_COUPON");
    }

    @Test
    void quote_rejectsEmptyCart() {
        when(cart.findByUserIdOrderByIdAsc(USER)).thenReturn(List.of());

        assertThatThrownBy(() -> service.quote(USER, new QuoteRequest(null, null)))
                .isInstanceOf(ApiException.class)
                .hasFieldOrPropertyWithValue("code", "EMPTY_CART");
    }

    @Test
    void quote_rejectsMoreGiftPointsThanBalance() {
        when(cart.findByUserIdOrderByIdAsc(USER)).thenReturn(List.of(line(1, "500.00", 1)));
        when(users.findGiftPoints(USER)).thenReturn(5);

        assertThatThrownBy(() -> service.quote(USER, new QuoteRequest(null, 6)))
                .isInstanceOf(ApiException.class)
                .hasFieldOrPropertyWithValue("code", "INSUFFICIENT_POINTS");
    }

    @Test
    void quote_redeemsGiftPoints() {
        when(cart.findByUserIdOrderByIdAsc(USER)).thenReturn(List.of(line(1, "500.00", 1)));
        when(users.findGiftPoints(USER)).thenReturn(20);

        Totals t = service.quote(USER, new QuoteRequest(null, 20));

        assertThat(t.giftPointsDiscount()).isEqualByComparingTo("20.00");
        assertThat(t.total()).isEqualByComparingTo("530.00");
    }

    // ---------- cancellation ----------

    private CustomerOrder order(CustomerOrder.Status status, Instant confirmedAt) {
        CustomerOrder o = new CustomerOrder();
        o.setId(1L);
        o.setUserId(USER);
        o.setStatus(status);
        o.setSubtotal(new BigDecimal("100"));
        o.setTax(BigDecimal.TEN);
        o.setDeliveryCharge(BigDecimal.ZERO);
        o.setTotal(new BigDecimal("110"));
        o.setShipFirstName("A");
        o.setShipLastName("B");
        o.setShipPhone("1234567");
        o.setShipLine1("x");
        o.setShipCity("c");
        o.setShipState("s");
        o.setShipPin("560001");
        o.setShipCountry("India");
        o.setConfirmedAt(confirmedAt);
        OrderItem i = new OrderItem();
        i.setOrder(o);
        i.setBookId(3L);
        i.setTitle("Book 3");
        i.setUnitPrice(new BigDecimal("100"));
        i.setQuantity(2);
        o.getItems().add(i);
        return o;
    }

    @Test
    void cancel_confirmedOrderWithin48Hours_restoresStockAndCancels() {
        CustomerOrder o = order(CustomerOrder.Status.CONFIRMED, NOW.minus(Duration.ofHours(47)));
        when(orders.findForUpdate(1L, USER)).thenReturn(Optional.of(o));
        when(orders.save(any())).thenAnswer(inv -> inv.getArgument(0));

        OrderDto dto = service.cancel(USER, 1L);

        assertThat(dto.status()).isEqualTo("CANCELLED");
        assertThat(dto.cancelledAt()).isEqualTo(NOW);
        verify(books).restoreStock(3L, 2);
    }

    @Test
    void cancel_confirmedOrderAfter48Hours_isRejected() {
        CustomerOrder o = order(CustomerOrder.Status.CONFIRMED, NOW.minus(Duration.ofHours(49)));
        when(orders.findForUpdate(1L, USER)).thenReturn(Optional.of(o));

        assertThatThrownBy(() -> service.cancel(USER, 1L))
                .isInstanceOf(ApiException.class)
                .hasFieldOrPropertyWithValue("code", "CANCEL_WINDOW_EXPIRED");
        assertThat(o.getStatus()).isEqualTo(CustomerOrder.Status.CONFIRMED);
    }

    @Test
    void cancel_alreadyCancelled_isRejected() {
        CustomerOrder o = order(CustomerOrder.Status.CANCELLED, NOW.minus(Duration.ofHours(1)));
        when(orders.findForUpdate(1L, USER)).thenReturn(Optional.of(o));

        assertThatThrownBy(() -> service.cancel(USER, 1L))
                .isInstanceOf(ApiException.class)
                .hasFieldOrPropertyWithValue("code", "ALREADY_CANCELLED");
    }

    @Test
    void cancel_pendingOrder_cancelsWithoutTouchingStock() {
        CustomerOrder o = order(CustomerOrder.Status.PENDING_PAYMENT, null);
        when(orders.findForUpdate(1L, USER)).thenReturn(Optional.of(o));
        when(orders.save(any())).thenAnswer(inv -> inv.getArgument(0));

        OrderDto dto = service.cancel(USER, 1L);

        assertThat(dto.status()).isEqualTo("CANCELLED");
        org.mockito.Mockito.verifyNoInteractions(books);
    }

    @Test
    void cancel_unknownOrder_isNotFound() {
        when(orders.findForUpdate(99L, USER)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.cancel(USER, 99L)).isInstanceOf(ApiException.class)
                .hasFieldOrPropertyWithValue("code", "NOT_FOUND");
    }
}
