package com.bookworm.repository;

import com.bookworm.domain.Review;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ReviewRepository extends JpaRepository<Review, Long> {

    List<Review> findByBookIdOrderByCreatedAtDesc(Long bookId);

    boolean existsByBookIdAndUserId(Long bookId, Long userId);

    long countByBookId(Long bookId);

    @Query("select avg(r.rating) from Review r where r.bookId = :bookId")
    Double averageRating(@Param("bookId") Long bookId);
}
