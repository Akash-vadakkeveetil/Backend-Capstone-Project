package com.bookworm.service;

import com.bookworm.config.AppProperties;
import com.bookworm.domain.Book;
import com.bookworm.domain.Category;
import com.bookworm.dto.Dtos.BookDetail;
import com.bookworm.dto.Dtos.BookSummary;
import com.bookworm.repository.ReviewRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class BookMapper {

    private final AppProperties props;
    private final ReviewRepository reviews;
    private final Clock clock;

    public LocalDate estimatedDelivery() {
        return LocalDate.now(clock).plusDays(props.shipping().deliveryDays());
    }

    private List<String> categoryNames(Book b) {
        return b.getCategories().stream().map(Category::getName).sorted().toList();
    }

    public BookSummary summary(Book b) {
        return new BookSummary(b.getId(), b.getTitle(), b.getAuthor().getName(), b.getFormat(), categoryNames(b),
                b.getPrice(), b.getCoverImageUrl(), estimatedDelivery());
    }

    public BookDetail detail(Book b) {
        Double avg = reviews.averageRating(b.getId());
        Double rounded = avg == null ? null : Math.round(avg * 10.0) / 10.0;
        return new BookDetail(b.getId(), b.getTitle(), b.getAuthor().getName(), b.getFormat(), categoryNames(b),
                b.getPrice(), b.getCoverImageUrl(), estimatedDelivery(), b.getDescription(),
                b.getPublisher().getName(), b.getLanguage(), b.getAuthor().getBio(), b.getUnitsSold(),
                b.getStock() > 0, rounded, reviews.countByBookId(b.getId()));
    }
}
