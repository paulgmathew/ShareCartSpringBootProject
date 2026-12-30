package com.sharecart.sharecart.price.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record StorePriceResponse(
        UUID storeId,
        String storeName,
        BigDecimal price,
        BigDecimal unitPrice,
        BigDecimal unitSize,
        BigDecimal quantity,
        String unit
) {
    public StorePriceResponse(UUID storeId, String storeName, BigDecimal price) {
        this(storeId, storeName, price, null, null, null, null);
    }
}
