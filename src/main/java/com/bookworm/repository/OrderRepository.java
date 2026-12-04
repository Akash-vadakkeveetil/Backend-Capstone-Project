package com.bookworm.repository;

import com.bookworm.domain.CustomerOrder;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OrderRepository extends JpaRepository<CustomerOrder, Long> {

    Page<CustomerOrder> findByUserId(Long userId, Pageable pageable);

    Optional<CustomerOrder> findByIdAndUserId(Long id, Long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from CustomerOrder o where o.id = :id and o.userId = :userId")
    Optional<CustomerOrder> findForUpdate(@Param("id") Long id, @Param("userId") Long userId);

    @Query("select distinct i.bookId from CustomerOrder o join o.items i "
            + "where o.userId = :userId and o.status = :status")
    List<Long> findBookIdsByUserAndStatus(@Param("userId") Long userId,
                                          @Param("status") CustomerOrder.Status status);
}
