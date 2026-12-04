package com.bookworm.service;

import com.bookworm.domain.Book;
import com.bookworm.domain.CartItem;
import com.bookworm.dto.Dtos.CartDto;
import com.bookworm.dto.Dtos.CartLine;
import com.bookworm.exception.ApiException;
import com.bookworm.repository.BookRepository;
import com.bookworm.repository.CartItemRepository;
import java.math.BigDecimal;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CartService {

    private static final int MAX_QTY = 10;

    private final CartItemRepository cart;
    private final BookRepository books;
    private final CatalogService catalog;
    private final BookMapper mapper;

    @Transactional(readOnly = true)
    public CartDto get(Long userId) {
        List<CartItem> items = cart.findByUserIdOrderByIdAsc(userId);
        List<CartLine> lines = items.stream()
                .map(i -> new CartLine(mapper.summary(i.getBook()), i.getQuantity(),
                        i.getBook().getPrice().multiply(BigDecimal.valueOf(i.getQuantity()))))
                .toList();
        BigDecimal subtotal = lines.stream().map(CartLine::lineTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        int count = lines.stream().mapToInt(CartLine::quantity).sum();
        var inCart = items.stream().map(i -> i.getBook().getId()).collect(java.util.stream.Collectors.toSet());
        var recs = catalog.recommendedFor(userId, 6).stream().filter(b -> !inCart.contains(b.id())).limit(3).toList();
        return new CartDto(lines, count, subtotal, recs);
    }

    @Transactional
    public CartDto add(Long userId, Long bookId, int quantity) {
        Book book = books.findById(bookId).orElseThrow(() -> ApiException.notFound("Book not found"));
        CartItem item = cart.findByUserIdAndBookId(userId, bookId).orElseGet(() -> {
            CartItem c = new CartItem();
            c.setUserId(userId);
            c.setBook(book);
            return c;
        });
        int total = item.getQuantity() + quantity;
        validateQuantity(book, total);
        item.setQuantity(total);
        cart.save(item);
        return get(userId);
    }

    @Transactional
    public CartDto setQuantity(Long userId, Long bookId, int quantity) {
        CartItem item = cart.findByUserIdAndBookId(userId, bookId)
                .orElseThrow(() -> ApiException.notFound("Item not in cart"));
        validateQuantity(item.getBook(), quantity);
        item.setQuantity(quantity);
        cart.save(item);
        return get(userId);
    }

    @Transactional
    public CartDto remove(Long userId, Long bookId) {
        cart.deleteByUserIdAndBookId(userId, bookId);
        return get(userId);
    }

    @Transactional
    public void clear(Long userId) {
        cart.deleteAllByUserId(userId);
    }

    @Transactional
    public CartDto addAll(Long userId, java.util.Map<Long, Integer> quantities) {
        for (var e : quantities.entrySet()) {
            Book book = books.findById(e.getKey()).orElse(null);
            if (book == null || book.getStock() <= 0) {
                continue;
            }
            CartItem item = cart.findByUserIdAndBookId(userId, book.getId()).orElseGet(() -> {
                CartItem c = new CartItem();
                c.setUserId(userId);
                c.setBook(book);
                return c;
            });
            item.setQuantity(Math.min(Math.min(item.getQuantity() + e.getValue(), MAX_QTY), book.getStock()));
            cart.save(item);
        }
        return get(userId);
    }

    private void validateQuantity(Book book, int quantity) {
        if (quantity > MAX_QTY) {
            throw ApiException.conflict("MAX_QUANTITY", "At most " + MAX_QTY + " copies per book");
        }
        if (quantity > book.getStock()) {
            throw ApiException.conflict("INSUFFICIENT_STOCK", "Only " + book.getStock() + " copies available");
        }
    }
}
