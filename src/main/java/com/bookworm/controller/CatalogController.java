package com.bookworm.controller;

import com.bookworm.domain.Book;
import com.bookworm.dto.Dtos.BookDetail;
import com.bookworm.dto.Dtos.BookSummary;
import com.bookworm.dto.Dtos.CategoryDto;
import com.bookworm.dto.Dtos.PageResponse;
import com.bookworm.dto.Dtos.PublisherDto;
import com.bookworm.dto.Dtos.ReviewDto;
import com.bookworm.dto.Dtos.ReviewRequest;
import com.bookworm.service.CatalogService;
import com.bookworm.service.ReviewService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class CatalogController {

    private final CatalogService catalog;
    private final ReviewService reviews;

    @GetMapping("/categories")
    public List<CategoryDto> categories() {
        return catalog.listCategories();
    }

    @GetMapping("/publishers")
    public List<PublisherDto> publishers() {
        return catalog.listPublishers();
    }

    @GetMapping("/books")
    public PageResponse<BookSummary> search(
            @RequestParam(required = false) @Size(max = 100) String q,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) Long publisherId,
            @RequestParam(required = false) @Size(max = 50) String language,
            @RequestParam(required = false) Book.Format format,
            @RequestParam(required = false) @DecimalMin("0") BigDecimal minPrice,
            @RequestParam(required = false) @DecimalMin("0") BigDecimal maxPrice,
            @RequestParam(required = false, defaultValue = "relevance") String sort,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "12") @Min(1) @Max(50) int size) {
        return catalog.search(q, categoryId, publisherId, language, format, minPrice, maxPrice, sort, page, size);
    }

    @GetMapping("/books/recommended")
    public List<BookSummary> recommended(@AuthenticationPrincipal Jwt jwt) {
        return catalog.recommendedFor(jwt == null ? null : Long.valueOf(jwt.getSubject()), 6);
    }

    @GetMapping("/books/bestsellers")
    public List<BookSummary> bestsellers() {
        return catalog.bestsellers();
    }

    @GetMapping("/books/new-launches")
    public List<BookSummary> newLaunches() {
        return catalog.newLaunches();
    }

    @GetMapping("/books/{bookId}")
    public BookDetail book(@PathVariable Long bookId) {
        return catalog.get(bookId);
    }

    @GetMapping("/books/{bookId}/related")
    public List<BookSummary> related(@PathVariable Long bookId) {
        return catalog.related(bookId);
    }

    @GetMapping("/books/{bookId}/reviews")
    public List<ReviewDto> listReviews(@PathVariable Long bookId) {
        return reviews.list(bookId);
    }

    @PostMapping("/books/{bookId}/reviews")
    @ResponseStatus(HttpStatus.CREATED)
    public ReviewDto addReview(@AuthenticationPrincipal Jwt jwt, @PathVariable Long bookId,
                               @Valid @RequestBody ReviewRequest req) {
        return reviews.add(Long.valueOf(jwt.getSubject()), bookId, req);
    }
}
