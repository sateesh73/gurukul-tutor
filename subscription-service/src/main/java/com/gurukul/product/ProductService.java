package com.gurukul.product;

import com.gurukul.dto.CreateProductRequest;
import com.gurukul.dto.ProductDto;

import java.util.List;

public interface ProductService {
    ProductDto create(CreateProductRequest request);
    ProductDto update(String productCode, CreateProductRequest request);
    ProductDto getActiveProduct(String productCode);
    List<ProductDto> findAllActive();
    List<ProductDto> findAll();
}
