package com.bookworm.service;

import com.bookworm.domain.Address;
import com.bookworm.dto.Dtos.AddressDto;
import com.bookworm.dto.Dtos.AddressRequest;
import com.bookworm.exception.ApiException;
import com.bookworm.repository.AddressRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AddressService {

    private static final int MAX_ADDRESSES = 10;

    private final AddressRepository addresses;

    @Transactional(readOnly = true)
    public List<AddressDto> list(Long userId) {
        return addresses.findByUserIdOrderByIdAsc(userId).stream().map(AddressService::toDto).toList();
    }

    @Transactional
    public AddressDto create(Long userId, AddressRequest req) {
        if (addresses.countByUserId(userId) >= MAX_ADDRESSES) {
            throw ApiException.conflict("ADDRESS_LIMIT", "You can save at most " + MAX_ADDRESSES + " addresses");
        }
        Address a = new Address();
        a.setUserId(userId);
        apply(a, req);
        if (Boolean.TRUE.equals(req.defaultAddress())) {
            addresses.clearDefault(userId);
            a.setDefaultAddress(true);
        }
        return toDto(addresses.save(a));
    }

    @Transactional
    public AddressDto update(Long userId, Long id, AddressRequest req) {
        Address a = addresses.findByIdAndUserId(id, userId)
                .orElseThrow(() -> ApiException.notFound("Address not found"));
        apply(a, req);
        if (Boolean.TRUE.equals(req.defaultAddress())) {
            addresses.clearDefault(userId);
            a.setDefaultAddress(true);
        } else if (Boolean.FALSE.equals(req.defaultAddress())) {
            a.setDefaultAddress(false);
        }
        return toDto(addresses.save(a));
    }

    @Transactional
    public void delete(Long userId, Long id) {
        Address a = addresses.findByIdAndUserId(id, userId)
                .orElseThrow(() -> ApiException.notFound("Address not found"));
        addresses.delete(a);
    }

    @Transactional(readOnly = true)
    public Address getOwned(Long userId, Long id) {
        return addresses.findByIdAndUserId(id, userId)
                .orElseThrow(() -> ApiException.notFound("Address not found"));
    }

    private void apply(Address a, AddressRequest r) {
        a.setFirstName(r.firstName().trim());
        a.setLastName(r.lastName().trim());
        a.setEmail(r.email());
        a.setPhone(r.phone().trim());
        a.setLine1(r.line1().trim());
        a.setLine2(r.line2());
        a.setCity(r.city().trim());
        a.setState(r.state().trim());
        a.setPin(r.pin());
        a.setCountry(r.country() == null || r.country().isBlank() ? "India" : r.country().trim());
    }

    public static AddressDto toDto(Address a) {
        return new AddressDto(a.getId(), a.getFirstName(), a.getLastName(), a.getEmail(), a.getPhone(), a.getLine1(),
                a.getLine2(), a.getCity(), a.getState(), a.getPin(), a.getCountry(), a.isDefaultAddress());
    }
}
