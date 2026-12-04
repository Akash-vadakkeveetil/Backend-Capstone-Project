package com.bookworm.repository;

import com.bookworm.domain.CartItem;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CartItemRepository extends JpaRepository<CartItem, Long> {

    @EntityGraph(attributePaths = {"book", "book.author", "book.publisher"})
    List<CartItem> findByUserIdOrderByIdAsc(Long userId);

    @EntityGraph(attributePaths = {"book"})
    Optional<CartItem> findByUserIdAndBookId(Long userId, Long bookId);

    @Modifying
    @Query("delete from CartItem c where c.userId = :userId")
    void deleteAllByUserId(@Param("userId") Long userId);

    @Modifying
    @Query("delete from CartItem c where c.userId = :userId and c.book.id = :bookId")
    void deleteByUserIdAndBookId(@Param("userId") Long userId, @Param("bookId") Long bookId);

    @Modifying
    @Query("delete from CartItem c where c.userId = :userId and c.book.id in :bookIds")
    void deleteByUserIdAndBookIds(@Param("userId") Long userId, @Param("bookIds") Collection<Long> bookIds);
}
