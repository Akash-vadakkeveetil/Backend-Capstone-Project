package com.bookworm.repository;

import com.bookworm.domain.User;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    @Query("select u.giftPoints from User u where u.id = :id")
    Integer findGiftPoints(@Param("id") Long id);

    @Modifying
    @Query("update User u set u.giftPoints = u.giftPoints - :points where u.id = :id and u.giftPoints >= :points")
    int deductPoints(@Param("id") Long id, @Param("points") int points);

    @Modifying
    @Query("update User u set u.giftPoints = u.giftPoints + :points where u.id = :id")
    int addPoints(@Param("id") Long id, @Param("points") int points);
}
