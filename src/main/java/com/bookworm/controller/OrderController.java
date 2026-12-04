package com.bookworm.controller;

import com.bookworm.dto.Dtos.BookDetail;
import com.bookworm.dto.Dtos.CartDto;
import com.bookworm.dto.Dtos.CreateBookRequest;
import com.bookworm.dto.Dtos.CreateOrderRequest;
import com.bookworm.dto.Dtos.GiftPointsDto;
import com.bookworm.dto.Dtos.OrderDto;
import com.bookworm.dto.Dtos.PageResponse;
import com.bookworm.dto.Dtos.PaymentRequest;
import com.bookworm.dto.Dtos.PaymentResult;
import com.bookworm.dto.Dtos.QuoteRequest;
import com.bookworm.dto.Dtos.ShipmentDto;
import com.bookworm.dto.Dtos.Totals;
import com.bookworm.service.CatalogService;
import com.bookworm.service.GiftPointsService;
import com.bookworm.service.OrderService;
import com.bookworm.service.PaymentService;
import com.bookworm.service.ShipmentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class OrderController {

    private final OrderService orders;
    private final PaymentService payments;
    private final ShipmentService shipments;
    private final GiftPointsService giftPoints;
    private final CatalogService catalog;

    private static Long uid(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }

    @PostMapping("/orders/quote")
    public Totals quote(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody QuoteRequest req) {
        return orders.quote(uid(jwt), req);
    }

    @PostMapping("/orders")
    @ResponseStatus(HttpStatus.CREATED)
    public OrderDto create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CreateOrderRequest req) {
        return orders.create(uid(jwt), req);
    }

    @GetMapping("/orders")
    public PageResponse<OrderDto> list(@AuthenticationPrincipal Jwt jwt,
                                       @RequestParam(defaultValue = "0") int page,
                                       @RequestParam(defaultValue = "10") int size) {
        return orders.list(uid(jwt), page, size);
    }

    @GetMapping("/orders/{orderId}")
    public OrderDto get(@AuthenticationPrincipal Jwt jwt, @PathVariable Long orderId) {
        return orders.get(uid(jwt), orderId);
    }

    @PostMapping("/orders/{orderId}/cancel")
    public OrderDto cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable Long orderId) {
        return orders.cancel(uid(jwt), orderId);
    }

    @PostMapping("/orders/{orderId}/buy-again")
    public CartDto buyAgain(@AuthenticationPrincipal Jwt jwt, @PathVariable Long orderId) {
        return orders.buyAgain(uid(jwt), orderId);
    }

    @PostMapping("/orders/{orderId}/payments")
    public PaymentResult pay(@AuthenticationPrincipal Jwt jwt, @PathVariable Long orderId,
                             @Valid @RequestBody PaymentRequest req) {
        return payments.pay(uid(jwt), orderId, req);
    }

    @GetMapping("/orders/{orderId}/shipment")
    public ShipmentDto shipment(@AuthenticationPrincipal Jwt jwt, @PathVariable Long orderId) {
        return shipments.get(uid(jwt), orderId);
    }

    @GetMapping("/gift-points")
    public GiftPointsDto giftPoints(@AuthenticationPrincipal Jwt jwt) {
        return giftPoints.get(uid(jwt));
    }

    @PostMapping("/admin/books")
    @ResponseStatus(HttpStatus.CREATED)
    public BookDetail createBook(@Valid @RequestBody CreateBookRequest req) {
        return catalog.create(req);
    }
}
