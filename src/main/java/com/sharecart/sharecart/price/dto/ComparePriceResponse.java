package com.sharecart.sharecart.price.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record ComparePriceResponse(
        BigDecimal lowestPrice,
        UUID lowestStoreId,
        String lowestStoreName,
        BigDecimal averagePrice,
        long totalEntries,
        BigDecimal lowestUnitPrice,
        BigDecimal lowestUnitSize,
        BigDecimal lowestQuantity,
        String lowestUnit
) {
    public ComparePriceResponse(
            BigDecimal lowestPrice,
            UUID lowestStoreId,
            String lowestStoreName,
            BigDecimal averagePrice,
            long totalEntries
    ) {
        this(lowestPrice, lowestStoreId, lowestStoreName, averagePrice, totalEntries, null, null, null, null);
    }
}
