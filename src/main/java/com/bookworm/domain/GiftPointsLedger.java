package com.bookworm.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "gift_points_ledger")
@Getter
@Setter
@NoArgsConstructor
public class GiftPointsLedger {

    public enum Reason { EARNED, REDEEMED, REFUNDED, REVERSED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long userId;

    private Long orderId;

    @Column(nullable = false)
    private int points;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Reason reason;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    public GiftPointsLedger(Long userId, Long orderId, int points, Reason reason) {
        this.userId = userId;
        this.orderId = orderId;
        this.points = points;
        this.reason = reason;
    }
}
