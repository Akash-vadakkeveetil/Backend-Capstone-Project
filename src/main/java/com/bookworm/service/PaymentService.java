package com.bookworm.service;

import com.bookworm.config.AppProperties;
import com.bookworm.domain.CustomerOrder;
import com.bookworm.domain.GiftPointsLedger;
import com.bookworm.domain.OrderItem;
import com.bookworm.domain.Payment;
import com.bookworm.domain.Shipment;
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
import java.math.RoundingMode;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.HexFormat;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Simulated payment gateway. Card data is validated and immediately discarded: only the last four
 * digits (masked) are ever stored or logged.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentService {

    private static final Pattern UPI = Pattern.compile("^[a-zA-Z0-9._-]{2,64}@[a-zA-Z]{2,32}$");
    private static final SecureRandom RANDOM = new SecureRandom();

    private final OrderRepository orders;
    private final PaymentRepository payments;
    private final ShipmentRepository shipments;
    private final BookRepository books;
    private final UserRepository users;
    private final CartItemRepository cart;
    private final GiftPointsLedgerRepository ledger;
    private final OrderService orderService;
    private final AppProperties props;
    private final Clock clock;

    @Transactional
    public PaymentResult pay(Long userId, Long orderId, PaymentRequest req) {
        CustomerOrder o = orders.findForUpdate(orderId, userId)
                .orElseThrow(() -> ApiException.notFound("Order not found"));
        if (o.getStatus() != CustomerOrder.Status.PENDING_PAYMENT) {
            throw ApiException.conflict("ORDER_NOT_PAYABLE", "Order is not awaiting payment");
        }
        Payment.Method method = parseMethod(req.method());
        String masked = validateInstrument(method, req);

        for (OrderItem i : o.getItems()) {
            if (books.decrementStock(i.getBookId(), i.getQuantity()) != 1) {
                throw ApiException.conflict("INSUFFICIENT_STOCK", "'" + i.getTitle() + "' is no longer available");
            }
        }
        if (o.getGiftPointsRedeemed() > 0) {
            if (users.deductPoints(userId, o.getGiftPointsRedeemed()) != 1) {
                throw ApiException.conflict("INSUFFICIENT_POINTS", "Gift points balance changed");
            }
            ledger.save(new GiftPointsLedger(userId, o.getId(), -o.getGiftPointsRedeemed(),
                    GiftPointsLedger.Reason.REDEEMED));
        }

        Payment p = new Payment();
        p.setOrderId(o.getId());
        p.setMethod(method);
        p.setStatus(Payment.Status.SUCCESS);
        p.setAmount(o.getTotal());
        p.setTransactionRef(newReference());
        p.setMaskedInstrument(masked);
        p = payments.save(p);

        o.setStatus(CustomerOrder.Status.CONFIRMED);
        o.setConfirmedAt(Instant.now(clock));

        int earned = o.getTotal().multiply(props.giftPoints().earnRate()).setScale(0, RoundingMode.DOWN).intValue();
        if (earned > 0) {
            users.addPoints(userId, earned);
            ledger.save(new GiftPointsLedger(userId, o.getId(), earned, GiftPointsLedger.Reason.EARNED));
        }

        Shipment s = new Shipment();
        s.setOrderId(o.getId());
        s.setStatus(Shipment.Status.PROCESSING);
        s.setEstimatedDeliveryDate(LocalDate.now(clock).plusDays(props.shipping().deliveryDays()));
        shipments.save(s);

        cart.deleteAllByUserId(userId);
        orders.save(o);
        log.info("Payment succeeded orderId={} paymentId={} method={}", o.getId(), p.getId(), method);
        return new PaymentResult(p.getId(), p.getStatus().name(), method.name(), p.getAmount(),
                p.getTransactionRef(), masked, "Your purchase is successful", orderService.toDto(o));
    }

    private Payment.Method parseMethod(String raw) {
        try {
            return Payment.Method.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw ApiException.badRequest("INVALID_PAYMENT_METHOD", "Unsupported payment method");
        }
    }

    /** Validates the instrument and returns a masked reference (never the full number). */
    private String validateInstrument(Payment.Method method, PaymentRequest r) {
        switch (method) {
            case CREDIT_CARD, DEBIT_CARD -> {
                if (r.cardNumber() == null || r.nameOnCard() == null || r.nameOnCard().isBlank()
                        || r.cvv() == null || r.expiry() == null) {
                    throw ApiException.badRequest("INVALID_CARD", "Card details are incomplete");
                }
                String digits = r.cardNumber().replaceAll("[\\s-]", "");
                if (!digits.matches("^[0-9]{13,19}$") || !luhn(digits)) {
                    throw ApiException.badRequest("INVALID_CARD", "Card number is invalid");
                }
                String[] parts = r.expiry().split("/");
                YearMonth expiry = YearMonth.of(Integer.parseInt(parts[1]), Integer.parseInt(parts[0]));
                if (expiry.isBefore(YearMonth.now(clock))) {
                    throw ApiException.badRequest("CARD_EXPIRED", "Card has expired");
                }
                return "XXXX-XXXX-XXXX-" + digits.substring(digits.length() - 4);
            }
            case UPI -> {
                if (r.upiId() == null || !UPI.matcher(r.upiId()).matches()) {
                    throw ApiException.badRequest("INVALID_UPI", "UPI id is invalid");
                }
                return "UPI:" + r.upiId().substring(0, Math.min(2, r.upiId().indexOf('@'))) + "***"
                        + r.upiId().substring(r.upiId().indexOf('@'));
            }
            case WALLET -> {
                return "WALLET";
            }
            default -> throw ApiException.badRequest("INVALID_PAYMENT_METHOD", "Unsupported payment method");
        }
    }

    private static boolean luhn(String digits) {
        int sum = 0;
        boolean alt = false;
        for (int i = digits.length() - 1; i >= 0; i--) {
            int n = digits.charAt(i) - '0';
            if (alt) {
                n *= 2;
                if (n > 9) {
                    n -= 9;
                }
            }
            sum += n;
            alt = !alt;
        }
        return sum % 10 == 0;
    }

    private static String newReference() {
        byte[] bytes = new byte[8];
        RANDOM.nextBytes(bytes);
        return "TXN-" + HexFormat.of().withUpperCase().formatHex(bytes);
    }
}
