package com.gurukul.product;

import com.gurukul.TestcontainersConfiguration;
import com.gurukul.dto.CreateProductRequest;
import com.gurukul.dto.ProductDto;
import com.gurukul.exception.DuplicateResourceException;
import com.gurukul.exception.ResourceNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
@DisplayName("Product Service Integration Tests")
class ProductServiceTest {

    @Autowired
    private ProductService productService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void cleanUp() {
        jdbcTemplate.execute("TRUNCATE TABLE products CASCADE");
    }

    @Test
    @DisplayName("Should create, update, list active/all, and enforce duplicate & active checks")
    void shouldManageProducts() {
        ProductDto created = productService.create(new CreateProductRequest(
                "course", "Course Platform", "Manage courses", new BigDecimal("199.00"), true));
        assertThat(created.productCode()).isEqualTo("COURSE");
        assertThat(created.active()).isTrue();

        assertThatThrownBy(() -> productService.create(new CreateProductRequest(
                "COURSE", "Dup", "Dup", new BigDecimal("10.00"), true)))
                .isInstanceOf(DuplicateResourceException.class);

        ProductDto inactive = productService.create(new CreateProductRequest(
                "NOTES", "Notes Platform", "Study notes", new BigDecimal("49.00"), false));
        assertThat(inactive.active()).isFalse();

        assertThat(productService.findAll()).hasSize(2);
        assertThat(productService.findAllActive()).hasSize(1);
        assertThat(productService.getActiveProduct("COURSE").productCode()).isEqualTo("COURSE");

        assertThatThrownBy(() -> productService.getActiveProduct("NOTES"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> productService.getActiveProduct("UNKNOWN"))
                .isInstanceOf(ResourceNotFoundException.class);

        ProductDto updated = productService.update("NOTES", new CreateProductRequest(
                "NOTES", "Notes Pro", "Updated", new BigDecimal("59.00"), true));
        assertThat(updated.name()).isEqualTo("Notes Pro");
        assertThat(updated.active()).isTrue();
        assertThat(productService.findAllActive()).hasSize(2);

        assertThatThrownBy(() -> productService.update("UNKNOWN", new CreateProductRequest(
                "UNKNOWN", "X", "X", new BigDecimal("1.00"), true)))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
