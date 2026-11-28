package com.gurukul.web;

import com.gurukul.dto.CreateProductRequest;
import com.gurukul.dto.ProductDto;
import com.gurukul.product.ProductService;
import com.gurukul.security.UserContext;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * REST controller for platform products (COURSE, NOTES, ONLINE_VIDEO, etc.).
 * Declaratively restricted to Gurukul Admin for mutations.
 */
@RestController
@RequestMapping("/api/v1/products")
@RequiredArgsConstructor
@Validated
public class ProductController {

    private final ProductService productService;

    @PostMapping
    @PreAuthorize("@subSecurity.isGurukulAdmin(authentication)")
    public ResponseEntity<ProductDto> create(@Valid @RequestBody CreateProductRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(productService.create(request));
    }

    @PutMapping("/{productCode}")
    @PreAuthorize("@subSecurity.isGurukulAdmin(authentication)")
    public ResponseEntity<ProductDto> update(
            @PathVariable String productCode,
            @Valid @RequestBody CreateProductRequest request) {
        return ResponseEntity.ok(productService.update(productCode, request));
    }

    @GetMapping
    public ResponseEntity<List<ProductDto>> listActive(Authentication authentication) {
        if (UserContext.isGurukulAdmin(authentication)) {
            return ResponseEntity.ok(productService.findAll());
        }
        return ResponseEntity.ok(productService.findAllActive());
    }
}
