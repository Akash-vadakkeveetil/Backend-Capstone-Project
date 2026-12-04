package com.bookworm.service;

import com.bookworm.dto.Dtos.GiftPointsDto;
import com.bookworm.dto.Dtos.PointsEntry;
import com.bookworm.repository.GiftPointsLedgerRepository;
import com.bookworm.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class GiftPointsService {

    private final UserRepository users;
    private final GiftPointsLedgerRepository ledger;

    @Transactional(readOnly = true)
    public GiftPointsDto get(Long userId) {
        Integer balance = users.findGiftPoints(userId);
        var history = ledger.findTop50ByUserIdOrderByIdDesc(userId).stream()
                .map(l -> new PointsEntry(l.getPoints(), l.getReason().name(), l.getOrderId(), l.getCreatedAt()))
                .toList();
        return new GiftPointsDto(balance == null ? 0 : balance, history);
    }
}
