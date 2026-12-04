package com.bookworm.domain;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.BatchSize;

@Entity
@Table(name = "orders")
@Getter
@Setter
@NoArgsConstructor
public class CustomerOrder {

    public enum Status { PENDING_PAYMENT, CONFIRMED, CANCELLED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status;

    @Column(nullable = false)
    private BigDecimal subtotal;

    @Column(nullable = false)
    private BigDecimal tax;

    @Column(nullable = false)
    private BigDecimal deliveryCharge;

    private String couponCode;

    @Column(nullable = false)
    private BigDecimal couponDiscount = BigDecimal.ZERO;

    @Column(nullable = false)
    private int giftPointsRedeemed;

    @Column(nullable = false)
    private BigDecimal giftPointsDiscount = BigDecimal.ZERO;

    @Column(nullable = false)
    private BigDecimal total;

    @Column(nullable = false)
    private String shipFirstName;
    @Column(nullable = false)
    private String shipLastName;
    @Column(nullable = false)
    private String shipPhone;
    @Column(nullable = false)
    private String shipLine1;
    private String shipLine2;
    @Column(nullable = false)
    private String shipCity;
    @Column(nullable = false)
    private String shipState;
    @Column(nullable = false)
    private String shipPin;
    @Column(nullable = false)
    private String shipCountry;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    private Instant confirmedAt;

    private Instant cancelledAt;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    @BatchSize(size = 50)
    private List<OrderItem> items = new ArrayList<>();
}
