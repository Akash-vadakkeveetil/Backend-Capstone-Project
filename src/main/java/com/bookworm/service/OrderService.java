package com.bookworm.service;

import com.bookworm.config.AppProperties;
import com.bookworm.domain.Address;
import com.bookworm.domain.CartItem;
import com.bookworm.domain.Coupon;
import com.bookworm.domain.CustomerOrder;
import com.bookworm.domain.GiftPointsLedger;
import com.bookworm.domain.OrderItem;
import com.bookworm.domain.Payment;
import com.bookworm.domain.Shipment;
import com.bookworm.dto.Dtos.AddressDto;
import com.bookworm.dto.Dtos.CartDto;
import com.bookworm.dto.Dtos.CreateOrderRequest;
import com.bookworm.dto.Dtos.OrderDto;
import com.bookworm.dto.Dtos.OrderLine;
import com.bookworm.dto.Dtos.PageResponse;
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
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class OrderService {

    private final OrderRepository orders;
    private final CartItemRepository cart;
    private final CartService cartService;
    private final AddressService addressService;
    private final CouponRepository coupons;
    private final UserRepository users;
    private final BookRepository books;
    private final PaymentRepository payments;
    private final ShipmentRepository shipments;
    private final GiftPointsLedgerRepository ledger;
    private final AppProperties props;
    private final Clock clock;

    // ---------- pricing ----------

    @Transactional(readOnly = true)
    public Totals quote(Long userId, QuoteRequest req) {
        List<CartItem> items = cart.findByUserIdOrderByIdAsc(userId);
        return price(userId, items, req == null ? null : req.couponCode(),
                req == null ? null : req.giftPointsToRedeem());
    }

    private Totals price(Long userId, List<CartItem> items, String couponCode, Integer pointsRequested) {
        if (items.isEmpty()) {
            throw ApiException.badRequest("EMPTY_CART", "Your cart is empty");
        }
        BigDecimal subtotal = items.stream()
                .map(i -> i.getBook().getPrice().multiply(BigDecimal.valueOf(i.getQuantity())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal tax = subtotal.multiply(props.order().taxRate()).setScale(2, RoundingMode.HALF_UP);
        BigDecimal delivery = subtotal.compareTo(props.order().freeDeliveryThreshold()) >= 0
                ? BigDecimal.ZERO : props.order().deliveryCharge();

        BigDecimal couponDiscount = BigDecimal.ZERO;
        if (couponCode != null && !couponCode.isBlank()) {
            Coupon c = coupons.findById(couponCode.trim().toUpperCase())
                    .filter(Coupon::isActive)
                    .filter(x -> x.getExpiresAt() == null || x.getExpiresAt().isAfter(Instant.now(clock)))
                    .orElseThrow(() -> ApiException.badRequest("INVALID_COUPON", "Coupon is invalid or expired"));
            couponDiscount = c.getDiscountType() == Coupon.DiscountType.FLAT
                    ? c.getDiscountValue()
                    : subtotal.multiply(c.getDiscountValue()).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
            couponDiscount = couponDiscount.min(subtotal).setScale(2, RoundingMode.HALF_UP);
        }

        BigDecimal payable = subtotal.add(tax).add(delivery).subtract(couponDiscount);
        int points = pointsRequested == null ? 0 : pointsRequested;
        BigDecimal pointsDiscount = BigDecimal.ZERO;
        if (points > 0) {
            Integer balance = users.findGiftPoints(userId);
            if (balance == null || points > balance) {
                throw ApiException.badRequest("INSUFFICIENT_POINTS", "Not enough gift points");
            }
            BigDecimal value = props.giftPoints().valuePerPoint();
            pointsDiscount = value.multiply(BigDecimal.valueOf(points)).setScale(2, RoundingMode.HALF_UP);
            if (pointsDiscount.compareTo(payable) > 0) {
                throw ApiException.badRequest("POINTS_EXCEED_PAYABLE", "Gift points exceed the payable amount");
            }
        }
        BigDecimal total = payable.subtract(pointsDiscount).setScale(2, RoundingMode.HALF_UP);
        return new Totals(subtotal.setScale(2, RoundingMode.HALF_UP), tax, delivery.setScale(2, RoundingMode.HALF_UP),
                couponDiscount, points, pointsDiscount, total);
    }

    // ---------- checkout ----------

    @Transactional
    public OrderDto create(Long userId, CreateOrderRequest req) {
        List<CartItem> items = cart.findByUserIdOrderByIdAsc(userId);
        Address address = addressService.getOwned(userId, req.addressId());
        Totals t = price(userId, items, req.couponCode(), req.giftPointsToRedeem());
        for (CartItem i : items) {
            if (i.getQuantity() > i.getBook().getStock()) {
                throw ApiException.conflict("INSUFFICIENT_STOCK",
                        "Not enough stock for '" + i.getBook().getTitle() + "'");
            }
        }
        CustomerOrder o = new CustomerOrder();
        o.setUserId(userId);
        o.setStatus(CustomerOrder.Status.PENDING_PAYMENT);
        o.setSubtotal(t.price());
        o.setTax(t.tax());
        o.setDeliveryCharge(t.deliveryCharge());
        o.setCouponCode(req.couponCode() == null || req.couponCode().isBlank()
                ? null : req.couponCode().trim().toUpperCase());
        o.setCouponDiscount(t.couponDiscount());
        o.setGiftPointsRedeemed(t.giftPointsRedeemed());
        o.setGiftPointsDiscount(t.giftPointsDiscount());
        o.setTotal(t.total());
        o.setShipFirstName(address.getFirstName());
        o.setShipLastName(address.getLastName());
        o.setShipPhone(address.getPhone());
        o.setShipLine1(address.getLine1());
        o.setShipLine2(address.getLine2());
        o.setShipCity(address.getCity());
        o.setShipState(address.getState());
        o.setShipPin(address.getPin());
        o.setShipCountry(address.getCountry());
        for (CartItem i : items) {
            OrderItem oi = new OrderItem();
            oi.setOrder(o);
            oi.setBookId(i.getBook().getId());
            oi.setTitle(i.getBook().getTitle());
            oi.setUnitPrice(i.getBook().getPrice());
            oi.setQuantity(i.getQuantity());
            o.getItems().add(oi);
        }
        o = orders.save(o);
        log.info("Order created orderId={} userId={}", o.getId(), userId);
        return toDto(o);
    }

    // ---------- reads ----------

    @Transactional(readOnly = true)
    public PageResponse<OrderDto> list(Long userId, int page, int size) {
        if (page < 0 || size < 1 || size > 50) {
            throw ApiException.badRequest("INVALID_PAGING", "page must be >= 0 and size between 1 and 50");
        }
        Page<CustomerOrder> p = orders.findByUserId(userId,
                PageRequest.of(page, size, Sort.by("createdAt").descending().and(Sort.by("id").descending())));
        return new PageResponse<>(p.getContent().stream().map(this::toDto).toList(), p.getNumber(), p.getSize(),
                p.getTotalElements(), p.getTotalPages());
    }

    @Transactional(readOnly = true)
    public OrderDto get(Long userId, Long orderId) {
        return toDto(orders.findByIdAndUserId(orderId, userId)
                .orElseThrow(() -> ApiException.notFound("Order not found")));
    }

    // ---------- cancel ----------

    @Transactional
    public OrderDto cancel(Long userId, Long orderId) {
        CustomerOrder o = orders.findForUpdate(orderId, userId)
                .orElseThrow(() -> ApiException.notFound("Order not found"));
        Instant now = Instant.now(clock);
        switch (o.getStatus()) {
            case CANCELLED -> throw ApiException.conflict("ALREADY_CANCELLED", "Order is already cancelled");
            case PENDING_PAYMENT -> {
                o.setStatus(CustomerOrder.Status.CANCELLED);
                o.setCancelledAt(now);
            }
            case CONFIRMED -> {
                if (now.isAfter(cancelDeadline(o))) {
                    throw ApiException.conflict("CANCEL_WINDOW_EXPIRED",
                            "Orders can only be cancelled within " + props.order().cancelWindowHours()
                                    + " hours of confirmation");
                }
                reverseConfirmedOrder(o);
                o.setStatus(CustomerOrder.Status.CANCELLED);
                o.setCancelledAt(now);
            }
            default -> throw new IllegalStateException("Unexpected status");
        }
        log.info("Order cancelled orderId={} userId={}", o.getId(), userId);
        return toDto(orders.save(o));
    }

    private void reverseConfirmedOrder(CustomerOrder o) {
        for (OrderItem i : o.getItems()) {
            books.restoreStock(i.getBookId(), i.getQuantity());
        }
        if (o.getGiftPointsRedeemed() > 0) {
            users.addPoints(o.getUserId(), o.getGiftPointsRedeemed());
            ledger.save(new GiftPointsLedger(o.getUserId(), o.getId(), o.getGiftPointsRedeemed(),
                    GiftPointsLedger.Reason.REFUNDED));
        }
        long earned = ledger.sumPoints(o.getId(), GiftPointsLedger.Reason.EARNED);
        if (earned > 0) {
            Integer balance = users.findGiftPoints(o.getUserId());
            int reverse = (int) Math.min(earned, balance == null ? 0 : balance);
            if (reverse > 0 && users.deductPoints(o.getUserId(), reverse) == 1) {
                ledger.save(new GiftPointsLedger(o.getUserId(), o.getId(), -reverse,
                        GiftPointsLedger.Reason.REVERSED));
            }
        }
        payments.findByOrderIdAndStatus(o.getId(), Payment.Status.SUCCESS)
                .forEach(p -> p.setStatus(Payment.Status.REFUNDED));
        shipments.findByOrderId(o.getId()).ifPresent(s -> s.setStatus(Shipment.Status.CANCELLED));
    }

    // ---------- buy again ----------

    @Transactional
    public CartDto buyAgain(Long userId, Long orderId) {
        CustomerOrder o = orders.findByIdAndUserId(orderId, userId)
                .orElseThrow(() -> ApiException.notFound("Order not found"));
        Map<Long, Integer> quantities = new LinkedHashMap<>();
        o.getItems().forEach(i -> quantities.merge(i.getBookId(), i.getQuantity(), Integer::sum));
        return cartService.addAll(userId, quantities);
    }

    // ---------- mapping ----------

    Instant cancelDeadline(CustomerOrder o) {
        return o.getConfirmedAt().plus(Duration.ofHours(props.order().cancelWindowHours()));
    }

    public OrderDto toDto(CustomerOrder o) {
        Instant cancellableUntil = null;
        if (o.getStatus() == CustomerOrder.Status.CONFIRMED && o.getConfirmedAt() != null
                && !Instant.now(clock).isAfter(cancelDeadline(o))) {
            cancellableUntil = cancelDeadline(o);
        }
        List<OrderLine> lines = o.getItems().stream()
                .map(i -> new OrderLine(i.getBookId(), i.getTitle(), i.getUnitPrice(), i.getQuantity())).toList();
        Totals totals = new Totals(o.getSubtotal(), o.getTax(), o.getDeliveryCharge(), o.getCouponDiscount(),
                o.getGiftPointsRedeemed(), o.getGiftPointsDiscount(), o.getTotal());
        AddressDto addr = new AddressDto(null, o.getShipFirstName(), o.getShipLastName(), null, o.getShipPhone(),
                o.getShipLine1(), o.getShipLine2(), o.getShipCity(), o.getShipState(), o.getShipPin(),
                o.getShipCountry(), false);
        return new OrderDto(o.getId(), o.getStatus().name(), lines, totals, o.getCouponCode(), addr,
                o.getCreatedAt(), o.getConfirmedAt(), o.getCancelledAt(), cancellableUntil);
    }
}
