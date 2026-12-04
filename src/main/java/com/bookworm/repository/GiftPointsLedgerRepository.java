package com.bookworm.repository;

import com.bookworm.domain.GiftPointsLedger;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface GiftPointsLedgerRepository extends JpaRepository<GiftPointsLedger, Long> {

    List<GiftPointsLedger> findTop50ByUserIdOrderByIdDesc(Long userId);

    @Query("select coalesce(sum(l.points), 0) from GiftPointsLedger l "
            + "where l.orderId = :orderId and l.reason = :reason")
    long sumPoints(@Param("orderId") Long orderId, @Param("reason") GiftPointsLedger.Reason reason);
}
