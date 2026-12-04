package com.bookworm.repository;

import com.bookworm.domain.Payment;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    List<Payment> findByOrderIdAndStatus(Long orderId, Payment.Status status);
}
