package com.bookworm.service;

import com.bookworm.dto.Dtos.ShipmentDto;
import com.bookworm.exception.ApiException;
import com.bookworm.repository.OrderRepository;
import com.bookworm.repository.ShipmentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ShipmentService {

    private final ShipmentRepository shipments;
    private final OrderRepository orders;

    @Transactional(readOnly = true)
    public ShipmentDto get(Long userId, Long orderId) {
        orders.findByIdAndUserId(orderId, userId).orElseThrow(() -> ApiException.notFound("Order not found"));
        return shipments.findByOrderId(orderId)
                .map(s -> new ShipmentDto(orderId, s.getStatus().name(), s.getEstimatedDeliveryDate()))
                .orElseThrow(() -> ApiException.notFound("Shipment not created yet"));
    }
}
