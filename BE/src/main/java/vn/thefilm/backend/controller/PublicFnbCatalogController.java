package vn.thefilm.backend.controller;

import java.util.List;

import jakarta.validation.constraints.Positive;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import vn.thefilm.backend.dto.AdminFnbDtos.ProductDto;
import vn.thefilm.backend.dto.ApiResponse;
import vn.thefilm.backend.dto.CustomerFnbProductDto;
import vn.thefilm.backend.service.impl.CounterFnbInventoryService;

@RestController
@Validated
@RequestMapping("/api/v1/public/bookings")
public class PublicFnbCatalogController {
    private final CounterFnbInventoryService inventoryService;

    public PublicFnbCatalogController(CounterFnbInventoryService inventoryService) {
        this.inventoryService = inventoryService;
    }

    @GetMapping("/fnb")
    public ApiResponse<List<CustomerFnbProductDto>> products(@RequestParam @Positive Long cinemaId) {
        List<CustomerFnbProductDto> products = inventoryService.products(cinemaId).stream()
                .map(this::toCustomerProduct)
                .toList();
        return ApiResponse.success(products);
    }

    private CustomerFnbProductDto toCustomerProduct(ProductDto product) {
        return new CustomerFnbProductDto(
                product.productId(), product.productCode(), product.productName(),
                product.imageUrl(),
                product.categoryCode(), product.categoryName(), product.unitCode(),
                product.unitPrice(), product.trackInventory() ? product.availableQuantity() : null);
    }
}
