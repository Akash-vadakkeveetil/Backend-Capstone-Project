package com.bookworm.service;

import com.bookworm.domain.Review;
import com.bookworm.domain.User;
import com.bookworm.dto.Dtos.ReviewDto;
import com.bookworm.dto.Dtos.ReviewRequest;
import com.bookworm.exception.ApiException;
import com.bookworm.repository.BookRepository;
import com.bookworm.repository.ReviewRepository;
import com.bookworm.repository.UserRepository;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ReviewService {

    private final ReviewRepository reviews;
    private final BookRepository books;
    private final UserRepository users;

    @Transactional(readOnly = true)
    public List<ReviewDto> list(Long bookId) {
        if (!books.existsById(bookId)) {
            throw ApiException.notFound("Book not found");
        }
        List<Review> list = reviews.findByBookIdOrderByCreatedAtDesc(bookId);
        Map<Long, User> authors = users.findAllById(list.stream().map(Review::getUserId).distinct().toList())
                .stream().collect(Collectors.toMap(User::getId, Function.identity()));
        return list.stream().map(r -> toDto(r, authors.get(r.getUserId()))).toList();
    }

    @Transactional
    public ReviewDto add(Long userId, Long bookId, ReviewRequest req) {
        if (!books.existsById(bookId)) {
            throw ApiException.notFound("Book not found");
        }
        if (reviews.existsByBookIdAndUserId(bookId, userId)) {
            throw ApiException.conflict("REVIEW_EXISTS", "You have already reviewed this book");
        }
        Review r = new Review();
        r.setBookId(bookId);
        r.setUserId(userId);
        r.setRating(req.rating());
        r.setComment(req.comment());
        return toDto(reviews.save(r), users.findById(userId).orElse(null));
    }

    private ReviewDto toDto(Review r, User u) {
        String name = u == null ? "Reader" : u.getFirstName() + " " + u.getLastName().charAt(0) + ".";
        return new ReviewDto(r.getId(), name, r.getRating(), r.getComment(), r.getCreatedAt());
    }
}
