package com.bookworm.service;

import com.bookworm.domain.Book;
import com.bookworm.domain.WishlistItem;
import com.bookworm.dto.Dtos.BookSummary;
import com.bookworm.exception.ApiException;
import com.bookworm.repository.BookRepository;
import com.bookworm.repository.WishlistItemRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class WishlistService {

    private final WishlistItemRepository wishlist;
    private final BookRepository books;
    private final BookMapper mapper;

    @Transactional(readOnly = true)
    public List<BookSummary> list(Long userId) {
        return wishlist.findByUserIdOrderByIdDesc(userId).stream().map(w -> mapper.summary(w.getBook())).toList();
    }

    @Transactional
    public void add(Long userId, Long bookId) {
        Book book = books.findById(bookId).orElseThrow(() -> ApiException.notFound("Book not found"));
        if (wishlist.findByUserIdAndBookId(userId, bookId).isEmpty()) {
            WishlistItem w = new WishlistItem();
            w.setUserId(userId);
            w.setBook(book);
            wishlist.save(w);
        }
    }

    @Transactional
    public void remove(Long userId, Long bookId) {
        wishlist.deleteByUserIdAndBookId(userId, bookId);
    }
}
