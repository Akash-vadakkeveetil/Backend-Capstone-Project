package com.bookworm.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@ConfigurationProperties(prefix = "app")
@Validated
public record AppProperties(Security security, Order order, GiftPoints giftPoints, Shipping shipping) {

    public record Security(@NotBlank @Size(min = 32) String jwtSecret, long jwtTtlMinutes) {
    }

    public record Order(int cancelWindowHours, java.math.BigDecimal taxRate,
                        java.math.BigDecimal freeDeliveryThreshold, java.math.BigDecimal deliveryCharge) {
    }

    public record GiftPoints(java.math.BigDecimal valuePerPoint, java.math.BigDecimal earnRate) {
    }

    public record Shipping(int deliveryDays) {
    }
}
