package com.bookworm.service;

import com.bookworm.domain.Author;
import com.bookworm.domain.Book;
import com.bookworm.domain.Category;
import com.bookworm.domain.CustomerOrder;
import com.bookworm.dto.Dtos.BookDetail;
import com.bookworm.dto.Dtos.BookSummary;
import com.bookworm.dto.Dtos.CategoryDto;
import com.bookworm.dto.Dtos.CreateBookRequest;
import com.bookworm.dto.Dtos.PageResponse;
import com.bookworm.dto.Dtos.PublisherDto;
import com.bookworm.exception.ApiException;
import com.bookworm.repository.AuthorRepository;
import com.bookworm.repository.BookRepository;
import com.bookworm.repository.BookSpecifications;
import com.bookworm.repository.CategoryRepository;
import com.bookworm.repository.OrderRepository;
import com.bookworm.repository.PublisherRepository;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CatalogService {

    private static final int MAX_PAGE_SIZE = 50;

    private final BookRepository books;
    private final CategoryRepository categories;
    private final PublisherRepository publishers;
    private final AuthorRepository authors;
    private final OrderRepository orders;
    private final BookMapper mapper;

    @Transactional(readOnly = true)
    public List<CategoryDto> listCategories() {
        return categories.findAllByOrderByIdAsc().stream().map(c -> new CategoryDto(c.getId(), c.getName())).toList();
    }

    @Transactional(readOnly = true)
    public List<PublisherDto> listPublishers() {
        return publishers.findAllByOrderByNameAsc().stream().map(p -> new PublisherDto(p.getId(), p.getName()))
                .toList();
    }

    @Transactional(readOnly = true)
    public PageResponse<BookSummary> search(String q, Long categoryId, Long publisherId, String language,
                                            Book.Format format, BigDecimal minPrice, BigDecimal maxPrice,
                                            String sort, int page, int size) {
        if (minPrice != null && maxPrice != null && minPrice.compareTo(maxPrice) > 0) {
            throw ApiException.badRequest("INVALID_PRICE_RANGE", "minPrice must not exceed maxPrice");
        }
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) {
            throw ApiException.badRequest("INVALID_PAGING", "page must be >= 0 and size between 1 and " + MAX_PAGE_SIZE);
        }
        Sort order = switch (sort == null ? "relevance" : sort) {
            case "price_asc" -> Sort.by("price").ascending().and(Sort.by("id"));
            case "price_desc" -> Sort.by("price").descending().and(Sort.by("id"));
            case "newest" -> Sort.by("createdAt").descending().and(Sort.by("id"));
            case "relevance" -> Sort.by("unitsSold").descending().and(Sort.by("id"));
            default -> throw ApiException.badRequest("INVALID_SORT", "Unsupported sort option");
        };
        Page<Book> result = books.findAll(
                BookSpecifications.search(q, categoryId, publisherId, language, format, minPrice, maxPrice),
                PageRequest.of(page, size, order));
        return new PageResponse<>(result.getContent().stream().map(mapper::summary).toList(), result.getNumber(),
                result.getSize(), result.getTotalElements(), result.getTotalPages());
    }

    @Transactional(readOnly = true)
    public BookDetail get(Long id) {
        return mapper.detail(books.findById(id).orElseThrow(() -> ApiException.notFound("Book not found")));
    }

    @Transactional(readOnly = true)
    public List<BookSummary> bestsellers() {
        return books.findTop6ByOrderByUnitsSoldDescIdAsc().stream().map(mapper::summary).toList();
    }

    @Transactional(readOnly = true)
    public List<BookSummary> newLaunches() {
        return books.findTop6ByOrderByCreatedAtDescIdAsc().stream().map(mapper::summary).toList();
    }

    @Transactional(readOnly = true)
    public List<BookSummary> related(Long bookId) {
        Book book = books.findById(bookId).orElseThrow(() -> ApiException.notFound("Book not found"));
        Set<Long> categoryIds = new HashSet<>();
        book.getCategories().forEach(c -> categoryIds.add(c.getId()));
        if (categoryIds.isEmpty()) {
            return List.of();
        }
        return books.findRelated(categoryIds, List.of(bookId), PageRequest.of(0, 3)).stream()
                .map(mapper::summary).toList();
    }

    /** Recommendations from the caller's confirmed order history; falls back to bestsellers. */
    @Transactional(readOnly = true)
    public List<BookSummary> recommendedFor(Long userId, int limit) {
        if (userId != null) {
            List<Long> purchased = orders.findBookIdsByUserAndStatus(userId, CustomerOrder.Status.CONFIRMED);
            if (!purchased.isEmpty()) {
                List<Long> categoryIds = books.findCategoryIdsOfBooks(purchased);
                if (!categoryIds.isEmpty()) {
                    List<Book> recs = books.findRelated(new HashSet<>(categoryIds), purchased,
                            PageRequest.of(0, limit));
                    if (!recs.isEmpty()) {
                        return recs.stream().map(mapper::summary).toList();
                    }
                }
            }
        }
        return books.findTop6ByOrderByUnitsSoldDescIdAsc().stream().limit(limit).map(mapper::summary).toList();
    }

    @Transactional
    public BookDetail create(CreateBookRequest req) {
        Book b = new Book();
        b.setTitle(req.title().trim());
        b.setDescription(req.description());
        b.setIsbn(req.isbn());
        Author author = authors.findFirstByNameIgnoreCase(req.authorName().trim()).orElseGet(() -> {
            Author a = new Author();
            a.setName(req.authorName().trim());
            return authors.save(a);
        });
        b.setAuthor(author);
        b.setPublisher(publishers.findById(req.publisherId())
                .orElseThrow(() -> ApiException.badRequest("UNKNOWN_PUBLISHER", "Publisher does not exist")));
        b.setLanguage(req.language() == null || req.language().isBlank() ? "English" : req.language().trim());
        b.setFormat(req.format());
        b.setPrice(req.price());
        b.setStock(req.stock());
        b.setCoverImageUrl(req.coverImageUrl());
        if (req.categoryIds() != null && !req.categoryIds().isEmpty()) {
            List<Category> found = categories.findAllById(req.categoryIds());
            if (found.size() != new HashSet<>(req.categoryIds()).size()) {
                throw ApiException.badRequest("UNKNOWN_CATEGORY", "One or more categories do not exist");
            }
            b.setCategories(new HashSet<>(new ArrayList<>(found)));
        }
        return mapper.detail(books.save(b));
    }
}
