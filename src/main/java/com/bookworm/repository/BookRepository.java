package com.bookworm.repository;

import com.bookworm.domain.Book;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BookRepository extends JpaRepository<Book, Long>, JpaSpecificationExecutor<Book> {

    @Override
    @EntityGraph(attributePaths = {"author", "publisher"})
    Optional<Book> findById(Long id);

    @Override
    @EntityGraph(attributePaths = {"author", "publisher"})
    Page<Book> findAll(Specification<Book> spec, Pageable pageable);

    @EntityGraph(attributePaths = {"author", "publisher"})
    List<Book> findTop6ByOrderByUnitsSoldDescIdAsc();

    @EntityGraph(attributePaths = {"author", "publisher"})
    List<Book> findTop6ByOrderByCreatedAtDescIdAsc();

    @Query("select distinct c.id from Book b join b.categories c where b.id in :bookIds")
    List<Long> findCategoryIdsOfBooks(@Param("bookIds") Collection<Long> bookIds);

    @EntityGraph(attributePaths = {"author", "publisher"})
    @Query("select distinct b from Book b join b.categories c "
            + "where c.id in :categoryIds and b.id not in :excludeIds "
            + "order by b.unitsSold desc, b.id asc")
    List<Book> findRelated(@Param("categoryIds") Collection<Long> categoryIds,
                           @Param("excludeIds") Collection<Long> excludeIds,
                           Pageable pageable);

    @Modifying
    @Query("update Book b set b.stock = b.stock - :qty, b.unitsSold = b.unitsSold + :qty "
            + "where b.id = :id and b.stock >= :qty")
    int decrementStock(@Param("id") Long id, @Param("qty") int qty);

    @Modifying
    @Query("update Book b set b.stock = b.stock + :qty, b.unitsSold = b.unitsSold - :qty where b.id = :id")
    int restoreStock(@Param("id") Long id, @Param("qty") int qty);
}
