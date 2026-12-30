package com.sharecart.sharecart.price.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record BestPriceSummaryResponse(
        UUID canonicalItemId,
        String itemName,
        BigDecimal lowestPrice,
        UUID storeId,
        String storeName,
        BigDecimal unitPrice,
        BigDecimal unitSize,
        BigDecimal quantity,
        String unit
) {
    public BestPriceSummaryResponse(
            UUID canonicalItemId,
            String itemName,
            BigDecimal lowestPrice,
            UUID storeId,
            String storeName
    ) {
        this(canonicalItemId, itemName, lowestPrice, storeId, storeName, null, null, null, null);
    }
}