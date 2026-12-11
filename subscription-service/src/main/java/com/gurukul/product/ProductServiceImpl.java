package com.gurukul.product;

import com.gurukul.dto.CreateProductRequest;
import com.gurukul.dto.ProductDto;
import com.gurukul.exception.DuplicateResourceException;
import com.gurukul.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.Caching;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Service implementation for platform product catalog management.
 * Package-protected within the product feature package.
 */
@Slf4j
@Service
@RequiredArgsConstructor
class ProductServiceImpl implements ProductService {

    private final ProductRepository productRepository;

    @Override
    @Caching(evict = {
            @CacheEvict(cacheNames = "products:active", allEntries = true),
            @CacheEvict(cacheNames = "products:all", allEntries = true)
    })
    public ProductDto create(CreateProductRequest request) {
        String code = request.productCode().trim().toUpperCase();
        if (productRepository.existsByProductCodeIgnoreCase(code)) {
            throw new DuplicateResourceException("Product already exists with code: " + code);
        }

        LocalDateTime now = LocalDateTime.now();
        Product product = Product.builder()
                .productCode(code)
                .name(request.name().trim())
                .description(request.description())
                .monthlyPrice(request.monthlyPrice())
                .active(request.active())
                .createdAt(now)
                .updatedAt(now)
                .build();

        Product saved = productRepository.save(product);
        log.info("[AUDIT] Product created: code={}, monthlyPrice={}, active={}", saved.getProductCode(), saved.getMonthlyPrice(), saved.isActive());
        return toDto(saved);
    }

    @Override
    @Caching(evict = {
            @CacheEvict(cacheNames = "products:active", allEntries = true),
            @CacheEvict(cacheNames = "products:all", allEntries = true)
    })
    public ProductDto update(String productCode, CreateProductRequest request) {
        String code = productCode.trim().toUpperCase();
        Product product = productRepository.findByProductCodeIgnoreCase(code)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found with code: " + code));

        product.setName(request.name().trim());
        product.setDescription(request.description());
        product.setMonthlyPrice(request.monthlyPrice());
        product.setActive(request.active());
        product.setUpdatedAt(LocalDateTime.now());

        Product saved = productRepository.save(product);
        log.info("[AUDIT] Product updated: code={}, monthlyPrice={}, active={}", saved.getProductCode(), saved.getMonthlyPrice(), saved.isActive());
        return toDto(saved);
    }

    @Override
    @Caching(evict = {
            @CacheEvict(cacheNames = "products:active", allEntries = true),
            @CacheEvict(cacheNames = "products:all", allEntries = true)
    })
    public ProductDto upsertFromResource(String productCode, String name, String description, BigDecimal price, boolean active) {
        String code = productCode.trim().toUpperCase();
        LocalDateTime now = LocalDateTime.now();
        Product product = productRepository.findByProductCodeIgnoreCase(code)
                .map(existing -> {
                    existing.setName(name.trim());
                    if (description != null && !description.isBlank()) {
                        existing.setDescription(description);
                    }
                    if (price != null) {
                        existing.setMonthlyPrice(price);
                    }
                    existing.setActive(active);
                    existing.setUpdatedAt(now);
                    return existing;
                })
                .orElseGet(() -> Product.builder()
                        .productCode(code)
                        .name(name.trim())
                        .description(description != null ? description : "Resource tool product")
                        .monthlyPrice(price != null ? price : BigDecimal.ZERO)
                        .active(active)
                        .createdAt(now)
                        .updatedAt(now)
                        .build());

        Product saved = productRepository.save(product);
        log.info("[SYNC] Resource product synced: code={}, monthlyPrice={}, active={}",
                saved.getProductCode(), saved.getMonthlyPrice(), saved.isActive());
        return toDto(saved);
    }

    @Override
    public ProductDto getActiveProduct(String productCode) {
        String code = productCode.trim().toUpperCase();
        Product product = productRepository.findByProductCodeIgnoreCase(code)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found with code: " + code));
        if (!product.isActive()) {
            throw new IllegalArgumentException("Product is not active: " + code);
        }
        return toDto(product);
    }

    @Override
    @Cacheable(cacheNames = "products:active", key = "'all'")
    public List<ProductDto> findAllActive() {
        return productRepository.findByActiveTrue().stream().map(this::toDto).toList();
    }

    @Override
    @Cacheable(cacheNames = "products:all", key = "'all'")
    public List<ProductDto> findAll() {
        return productRepository.findAll().stream().map(this::toDto).toList();
    }

    private ProductDto toDto(Product p) {
        return new ProductDto(
                p.getProductId(),
                p.getProductCode(),
                p.getName(),
                p.getDescription(),
                p.getMonthlyPrice(),
                p.isActive(),
                p.getCreatedAt(),
                p.getUpdatedAt()
        );
    }
}
