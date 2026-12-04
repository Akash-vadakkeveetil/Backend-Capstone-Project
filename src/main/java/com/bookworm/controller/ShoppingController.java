package com.bookworm.controller;

import com.bookworm.dto.Dtos.AddressDto;
import com.bookworm.dto.Dtos.AddressRequest;
import com.bookworm.dto.Dtos.BookSummary;
import com.bookworm.dto.Dtos.CartDto;
import com.bookworm.dto.Dtos.CartItemRequest;
import com.bookworm.dto.Dtos.QuantityRequest;
import com.bookworm.service.AddressService;
import com.bookworm.service.CartService;
import com.bookworm.service.WishlistService;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class ShoppingController {

    private final CartService cart;
    private final WishlistService wishlist;
    private final AddressService addresses;

    private static Long uid(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }

    // ---------- cart ----------
    @GetMapping("/cart")
    public CartDto getCart(@AuthenticationPrincipal Jwt jwt) {
        return cart.get(uid(jwt));
    }

    @PostMapping("/cart/items")
    public CartDto addToCart(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CartItemRequest req) {
        return cart.add(uid(jwt), req.bookId(), req.quantity());
    }

    @PutMapping("/cart/items/{bookId}")
    public CartDto setQuantity(@AuthenticationPrincipal Jwt jwt, @PathVariable Long bookId,
                               @Valid @RequestBody QuantityRequest req) {
        return cart.setQuantity(uid(jwt), bookId, req.quantity());
    }

    @DeleteMapping("/cart/items/{bookId}")
    public CartDto removeFromCart(@AuthenticationPrincipal Jwt jwt, @PathVariable Long bookId) {
        return cart.remove(uid(jwt), bookId);
    }

    @DeleteMapping("/cart")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void clearCart(@AuthenticationPrincipal Jwt jwt) {
        cart.clear(uid(jwt));
    }

    // ---------- wishlist ----------
    @GetMapping("/wishlist")
    public List<BookSummary> getWishlist(@AuthenticationPrincipal Jwt jwt) {
        return wishlist.list(uid(jwt));
    }

    @PutMapping("/wishlist/{bookId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void addToWishlist(@AuthenticationPrincipal Jwt jwt, @PathVariable Long bookId) {
        wishlist.add(uid(jwt), bookId);
    }

    @DeleteMapping("/wishlist/{bookId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeFromWishlist(@AuthenticationPrincipal Jwt jwt, @PathVariable Long bookId) {
        wishlist.remove(uid(jwt), bookId);
    }

    // ---------- addresses ----------
    @GetMapping("/addresses")
    public List<AddressDto> listAddresses(@AuthenticationPrincipal Jwt jwt) {
        return addresses.list(uid(jwt));
    }

    @PostMapping("/addresses")
    @ResponseStatus(HttpStatus.CREATED)
    public AddressDto createAddress(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody AddressRequest req) {
        return addresses.create(uid(jwt), req);
    }

    @PutMapping("/addresses/{addressId}")
    public AddressDto updateAddress(@AuthenticationPrincipal Jwt jwt, @PathVariable Long addressId,
                                    @Valid @RequestBody AddressRequest req) {
        return addresses.update(uid(jwt), addressId, req);
    }

    @DeleteMapping("/addresses/{addressId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteAddress(@AuthenticationPrincipal Jwt jwt, @PathVariable Long addressId) {
        addresses.delete(uid(jwt), addressId);
    }
}
