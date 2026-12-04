package com.bookworm.dto;

import com.bookworm.domain.Book;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public final class Dtos {

    private Dtos() {
    }

    // ---------- auth ----------
    public record RegisterRequest(
            @NotBlank @Email @Size(max = 255) String email,
            @NotBlank @Size(min = 8, max = 72) String password,
            @NotBlank @Size(max = 100) String firstName,
            @NotBlank @Size(max = 100) String lastName,
            @Size(max = 20) String phone) {
    }

    public record LoginRequest(@NotBlank @Size(max = 255) String email,
                               @NotBlank @Size(max = 72) String password) {
    }

    public record TokenResponse(String accessToken, String tokenType, long expiresInSeconds) {
    }

    public record UserProfile(Long id, String email, String firstName, String lastName, String phone,
                              String role, int giftPoints) {
    }

    // ---------- catalogue ----------
    public record CategoryDto(Long id, String name) {
    }

    public record PublisherDto(Long id, String name) {
    }

    public record BookSummary(Long id, String title, String author, Book.Format format, List<String> categories,
                              BigDecimal price, String coverImageUrl, LocalDate estimatedDeliveryDate) {
    }

    public record BookDetail(Long id, String title, String author, Book.Format format, List<String> categories,
                             BigDecimal price, String coverImageUrl, LocalDate estimatedDeliveryDate,
                             String description, String publisher, String language, String authorBio,
                             int unitsSold, boolean inStock, Double averageRating, long reviewCount) {
    }

    public record PageResponse<T>(List<T> content, int page, int size, long totalElements, int totalPages) {
    }

    public record CreateBookRequest(
            @NotBlank @Size(max = 255) String title,
            @Size(max = 4000) String description,
            @Size(max = 20) String isbn,
            @NotBlank @Size(max = 150) String authorName,
            @NotNull Long publisherId,
            List<Long> categoryIds,
            @Size(max = 50) String language,
            @NotNull Book.Format format,
            @NotNull @DecimalMin("0.00") BigDecimal price,
            @NotNull @Min(0) Integer stock,
            @Size(max = 500) String coverImageUrl) {
    }

    // ---------- reviews ----------
    public record ReviewRequest(@NotNull @Min(1) @Max(5) Integer rating, @Size(max = 100) String comment) {
    }

    public record ReviewDto(Long id, String reviewer, int rating, String comment, Instant createdAt) {
    }

    // ---------- cart ----------
    public record CartItemRequest(@NotNull Long bookId, @NotNull @Min(1) @Max(10) Integer quantity) {
    }

    public record QuantityRequest(@NotNull @Min(1) @Max(10) Integer quantity) {
    }

    public record CartLine(BookSummary book, int quantity, BigDecimal lineTotal) {
    }

    public record CartDto(List<CartLine> items, int itemCount, BigDecimal subtotal,
                          List<BookSummary> recommendations) {
    }

    // ---------- addresses ----------
    public record AddressRequest(
            @NotBlank @Size(max = 100) String firstName,
            @NotBlank @Size(max = 100) String lastName,
            @Email @Size(max = 255) String email,
            @NotBlank @Pattern(regexp = "^[0-9+\\-\\s]{7,20}$") String phone,
            @NotBlank @Size(max = 255) String line1,
            @Size(max = 255) String line2,
            @NotBlank @Size(max = 100) String city,
            @NotBlank @Size(max = 100) String state,
            @NotBlank @Pattern(regexp = "^[0-9]{6}$") String pin,
            @Size(max = 100) String country,
            Boolean defaultAddress) {
    }

    public record AddressDto(Long id, String firstName, String lastName, String email, String phone, String line1,
                             String line2, String city, String state, String pin, String country,
                             boolean defaultAddress) {
    }

    // ---------- orders ----------
    public record QuoteRequest(@Size(max = 40) String couponCode, @Min(0) Integer giftPointsToRedeem) {
    }

    public record CreateOrderRequest(@NotNull Long addressId, @Size(max = 40) String couponCode,
                                     @Min(0) Integer giftPointsToRedeem) {
    }

    public record Totals(BigDecimal price, BigDecimal tax, BigDecimal deliveryCharge, BigDecimal couponDiscount,
                         int giftPointsRedeemed, BigDecimal giftPointsDiscount, BigDecimal total) {
    }

    public record OrderLine(Long bookId, String title, BigDecimal unitPrice, int quantity) {
    }

    public record OrderDto(Long id, String status, List<OrderLine> items, Totals totals, String couponCode,
                           AddressDto shippingAddress, Instant createdAt, Instant confirmedAt,
                           Instant cancelledAt, Instant cancellableUntil) {
    }

    // ---------- payments / shipping / points ----------
    public record PaymentRequest(
            @NotNull String method,
            @Size(max = 25) String cardNumber,
            @Size(max = 100) String nameOnCard,
            @Pattern(regexp = "^[0-9]{3,4}$") String cvv,
            @Pattern(regexp = "^(0[1-9]|1[0-2])/[0-9]{4}$") String expiry,
            @Size(max = 100) String upiId) {
    }

    public record PaymentResult(Long paymentId, String status, String method, BigDecimal amount,
                                String transactionRef, String maskedInstrument, String message, OrderDto order) {
    }

    public record ShipmentDto(Long orderId, String status, LocalDate estimatedDeliveryDate) {
    }

    public record PointsEntry(int points, String reason, Long orderId, Instant createdAt) {
    }

    public record GiftPointsDto(int balance, List<PointsEntry> history) {
    }
}
