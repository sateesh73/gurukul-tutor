package com.gurukul.product;

import com.gurukul.dto.CreateProductRequest;
import com.gurukul.dto.ProductDto;

import java.math.BigDecimal;
import java.util.List;

public interface ProductService {
    ProductDto create(CreateProductRequest request);
    ProductDto update(String productCode, CreateProductRequest request);
    ProductDto upsertFromResource(String productCode, String name, String description, BigDecimal price, boolean active);
    ProductDto getActiveProduct(String productCode);
    List<ProductDto> findAllActive();
    List<ProductDto> findAll();
}
