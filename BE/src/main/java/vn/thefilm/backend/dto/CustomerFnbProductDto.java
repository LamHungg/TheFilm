package vn.thefilm.backend.dto;

import java.math.BigDecimal;

public record CustomerFnbProductDto(
        Long productId,
        String productCode,
        String productName,
        String imageUrl,
        String categoryCode,
        String categoryName,
        String unitCode,
        BigDecimal unitPrice,
        BigDecimal availableQuantity
) {
}
