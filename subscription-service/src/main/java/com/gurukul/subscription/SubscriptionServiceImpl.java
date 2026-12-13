package com.gurukul.subscription;

import com.gurukul.client.CourseClient;
import com.gurukul.dto.CheckoutOrderDto;
import com.gurukul.dto.CompanySubscriptionDto;
import com.gurukul.dto.CreateCheckoutRequest;
import com.gurukul.dto.EnrollCompanyProductRequest;
import com.gurukul.dto.ProductDto;
import com.gurukul.dto.PurchaseOrderDto;
import com.gurukul.dto.StudentPurchaseItemRequest;
import com.gurukul.dto.StudentSubscribePackageRequest;
import com.gurukul.dto.StudentSubscriptionDto;
import com.gurukul.dto.SubscriptionPackage;
import com.gurukul.dto.SubscriptionStatus;
import com.gurukul.exception.DuplicateResourceException;
import com.gurukul.exception.ResourceNotFoundException;
import com.gurukul.product.ProductService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.Caching;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Service implementation managing B2B company product subscriptions and B2C student subscriptions.
 * Package-protected within the subscription feature package.
 */
@Slf4j
@Service
@RequiredArgsConstructor
class SubscriptionServiceImpl implements SubscriptionService {

    private static final int DEFAULT_DURATION_DAYS = 30;

    private final CompanySubscriptionRepository companySubRepository;
    private final StudentSubscriptionRepository studentSubRepository;
    private final PurchaseOrderRepository orderRepository;
    private final ProductService productService;
    private final CourseClient courseClient;

    @Override
    @Caching(evict = {
            @CacheEvict(cacheNames = "subscriptions:companyList", key = "#companyId"),
            @CacheEvict(cacheNames = "subscriptions:companyActive", allEntries = true)
    })
    public CompanySubscriptionDto enrollCompanyProduct(Long companyId, String actorUserId, EnrollCompanyProductRequest request) {
        ProductDto product = productService.getActiveProduct(request.productCode());
        String code = product.productCode();
        int durationDays = request.durationDays() != null ? request.durationDays() : DEFAULT_DURATION_DAYS;
        LocalDateTime now = LocalDateTime.now();

        CompanySubscription sub = companySubRepository.findByCompanyIdAndProductCodeIgnoreCase(companyId, code)
                .orElseGet(() -> CompanySubscription.builder()
                        .companyId(companyId)
                        .productCode(code)
                        .createdAt(now)
                        .build());

        sub.setStatus(SubscriptionStatus.ACTIVE);
        sub.setStartDate(now);
        sub.setEndDate(now.plusDays(durationDays));
        sub.setUpdatedAt(now);

        CompanySubscription saved = companySubRepository.save(sub);
        recordOrder(actorUserId, companyId, "COMPANY_PRODUCT", code, code, product.monthlyPrice(), now);
        log.info("[AUDIT] Company product enrolled: companyId={}, productCode={}, actorUserId={}, endDate={}",
                companyId, code, actorUserId, saved.getEndDate());
        return toCompanyDto(saved);
    }

    @Override
    @Caching(evict = {
            @CacheEvict(cacheNames = "subscriptions:companyList", key = "#companyId"),
            @CacheEvict(cacheNames = "subscriptions:companyActive", allEntries = true)
    })
    public CompanySubscriptionDto cancelCompanyProduct(Long companyId, String productCode) {
        String code = productCode.trim().toUpperCase();
        CompanySubscription sub = companySubRepository.findByCompanyIdAndProductCodeIgnoreCase(companyId, code)
                .orElseThrow(() -> new ResourceNotFoundException("Company subscription not found for product: " + code));

        sub.setStatus(SubscriptionStatus.CANCELLED);
        sub.setUpdatedAt(LocalDateTime.now());
        return toCompanyDto(companySubRepository.save(sub));
    }

    @Override
    @Cacheable(cacheNames = "subscriptions:companyList", key = "#companyId")
    public List<CompanySubscriptionDto> getCompanySubscriptions(Long companyId) {
        return companySubRepository.findByCompanyId(companyId).stream()
                .map(this::toCompanyDto)
                .toList();
    }

    @Override
    @Cacheable(cacheNames = "subscriptions:companyActive", key = "#companyId + ':' + #productCode.trim().toUpperCase()")
    public boolean isCompanyProductActive(Long companyId, String productCode) {
        String code = productCode.trim().toUpperCase();
        return companySubRepository.findByCompanyIdAndProductCodeIgnoreCase(companyId, code)
                .map(sub -> sub.isActiveAt(LocalDateTime.now()))
                .orElse(false);
    }

    @Override
    public StudentSubscriptionDto subscribeStudentPackage(String userId, Long companyId, StudentSubscribePackageRequest request) {
        String code = request.productCode().trim().toUpperCase();
        requireCompanyProductActive(companyId, code);

        if (request.subscriptionPackage() == SubscriptionPackage.NONE) {
            throw new IllegalArgumentException("Cannot subscribe to package NONE; purchase an individual item instead.");
        }

        int durationDays = request.durationDays() != null ? request.durationDays() : DEFAULT_DURATION_DAYS;
        LocalDateTime now = LocalDateTime.now();

        StudentSubscription sub = findOrCreateStudentSub(userId, companyId, code, now);
        sub.setActivePackage(request.subscriptionPackage());
        sub.setStatus(SubscriptionStatus.ACTIVE);
        sub.setPackageStartDate(now);
        sub.setPackageEndDate(now.plusDays(durationDays));
        sub.setUpdatedAt(now);

        StudentSubscription saved = studentSubRepository.save(sub);
        recordOrder(userId, companyId, "STUDENT_PACKAGE", code, request.subscriptionPackage().name(), BigDecimal.ZERO, now);
        return toStudentDto(saved);
    }

    @Override
    public StudentSubscriptionDto purchaseStudentItem(String userId, Long companyId, StudentPurchaseItemRequest request) {
        String code = request.productCode().trim().toUpperCase();
        requireCompanyProductActive(companyId, code);

        BigDecimal orderAmount = request.amount() != null ? request.amount() : BigDecimal.ZERO;
        if ("COURSE".equals(code)) {
            CourseClient.CourseSummary course = courseClient.getCourseSummary(request.itemId());
            if (course != null) {
                if (!"PUBLISHED".equalsIgnoreCase(course.status())) {
                    throw new IllegalArgumentException("Course is not published for purchase: " + request.itemId());
                }
                BigDecimal authoritativePrice = course.price() != null ? course.price() : BigDecimal.ZERO;
                if (request.amount() == null || request.amount().compareTo(authoritativePrice) != 0) {
                    throw new IllegalArgumentException(
                            "Purchase amount mismatch for course " + request.itemId()
                                    + ": expected " + authoritativePrice + " but got " + request.amount());
                }
                orderAmount = authoritativePrice;
            }
        }

        LocalDateTime now = LocalDateTime.now();
        StudentSubscription sub = findOrCreateStudentSub(userId, companyId, code, now);

        if (sub.getPurchasedItemIds() == null) {
            sub.setPurchasedItemIds(new LinkedHashSet<>());
        }
        if (sub.getPurchasedItemIds().contains(request.itemId())) {
            throw new DuplicateResourceException("Item already purchased: " + request.itemId());
        }

        sub.getPurchasedItemIds().add(request.itemId());
        sub.setUpdatedAt(now);

        StudentSubscription saved = studentSubRepository.save(sub);
        recordOrder(userId, companyId, "STUDENT_ITEM", code, request.itemId(), orderAmount, now);
        return toStudentDto(saved);
    }

    @Override
    public StudentSubscriptionDto cancelStudentPackage(String userId, Long companyId, String productCode) {
        String code = productCode.trim().toUpperCase();
        StudentSubscription sub = studentSubRepository.findByUserIdAndCompanyIdAndProductCodeIgnoreCase(userId, companyId, code)
                .orElseThrow(() -> new ResourceNotFoundException("Student subscription not found for product: " + code));

        if (sub.getActivePackage() == SubscriptionPackage.NONE || sub.getStatus() == SubscriptionStatus.CANCELLED) {
            throw new IllegalArgumentException("No active package subscription to cancel.");
        }

        sub.setStatus(SubscriptionStatus.CANCELLED);
        sub.setUpdatedAt(LocalDateTime.now());
        return toStudentDto(studentSubRepository.save(sub));
    }

    @Override
    public List<StudentSubscriptionDto> getStudentSubscriptions(String userId, Long companyId) {
        return studentSubRepository.findByUserIdAndCompanyId(userId, companyId).stream()
                .map(this::toStudentDto)
                .toList();
    }

    @Override
    public boolean hasStudentItemAccess(String userId, Long companyId, String productCode,
                                        String itemId, SubscriptionPackage itemPackage) {
        String code = productCode.trim().toUpperCase();
        if (!isCompanyProductActive(companyId, code)) {
            return false;
        }
        Optional<StudentSubscription> optSub = studentSubRepository
                .findByUserIdAndCompanyIdAndProductCodeIgnoreCase(userId, companyId, code);
        if (optSub.isEmpty()) {
            return false;
        }

        StudentSubscription sub = optSub.get();
        if (sub.getPurchasedItemIds() != null && sub.getPurchasedItemIds().contains(itemId)) {
            return true;
        }

        return sub.hasActivePackageAt(LocalDateTime.now())
                && sub.getActivePackage().includes(itemPackage);
    }

    @Override
    public List<PurchaseOrderDto> getMyOrders(String userId, Long companyId) {
        return orderRepository.findByUserIdAndCompanyIdOrderByCreatedAtDesc(userId, companyId).stream()
                .map(o -> new PurchaseOrderDto(
                        o.getOrderId(), o.getUserId(), o.getCompanyId(),
                        o.getSubscriptionType(), o.getProductCode(), o.getReferenceId(),
                        o.getAmount(), o.getStatus(), o.getCreatedAt()))
                .toList();
    }

    @Override
    public CheckoutOrderDto createCheckout(String userId, Long companyId, CreateCheckoutRequest request) {
        String code = request.productCode().trim().toUpperCase();
        requireCompanyProductActive(companyId, code);

        ProductDto product = productService.getActiveProduct(code);
        BigDecimal baseMonthly = product.monthlyPrice() != null ? product.monthlyPrice() : BigDecimal.ZERO;

        BigDecimal tierMultiplier = switch (request.subscriptionPackage()) {
            case SILVER -> BigDecimal.ONE;
            case GOLD -> BigDecimal.valueOf(1.5);
            case PLATINUM -> BigDecimal.valueOf(2.0);
            case NONE -> BigDecimal.ZERO;
        };
        BigDecimal months = BigDecimal.valueOf(Math.max(1, Math.ceil(request.durationDays() / 30.0)));
        BigDecimal amount = baseMonthly.multiply(tierMultiplier).multiply(months);
        String method = (request.paymentMethod() != null && !request.paymentMethod().isBlank())
                ? request.paymentMethod().trim().toUpperCase()
                : "CARD";

        LocalDateTime now = LocalDateTime.now();
        String ref = request.subscriptionPackage().name() + ":" + request.durationDays() + ":" + method;
        PurchaseOrder saved = orderRepository.save(PurchaseOrder.builder()
                .userId(userId)
                .companyId(companyId)
                .subscriptionType("CHECKOUT_PACKAGE")
                .productCode(code)
                .referenceId(ref)
                .amount(amount)
                .status("PENDING")
                .createdAt(now)
                .build());

        return new CheckoutOrderDto(
                saved.getOrderId(),
                code,
                request.subscriptionPackage().name(),
                request.durationDays(),
                amount,
                method,
                saved.getStatus(),
                "INV-" + saved.getOrderId().substring(0, Math.min(8, saved.getOrderId().length())).toUpperCase(),
                saved.getCreatedAt()
        );
    }

    @Override
    public CheckoutOrderDto confirmCheckout(String userId, Long companyId, String orderId, String paymentReference) {
        PurchaseOrder order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Checkout order not found: " + orderId));
        if (!order.getUserId().equals(userId) || !order.getCompanyId().equals(companyId)) {
            throw new AccessDeniedException("Not authorized to confirm this checkout order");
        }

        String[] parts = order.getReferenceId() != null ? order.getReferenceId().split(":") : new String[0];
        SubscriptionPackage pkg = parts.length > 0 ? SubscriptionPackage.valueOf(parts[0]) : SubscriptionPackage.SILVER;
        int days = parts.length > 1 ? Integer.parseInt(parts[1]) : 30;
        String method = parts.length > 2 ? parts[2] : "CARD";

        if (!"PAID".equalsIgnoreCase(order.getStatus())) {
            LocalDateTime now = LocalDateTime.now();
            StudentSubscription sub = findOrCreateStudentSub(userId, companyId, order.getProductCode(), now);
            sub.setActivePackage(pkg);
            sub.setStatus(SubscriptionStatus.ACTIVE);
            sub.setPackageStartDate(now);
            sub.setPackageEndDate(now.plusDays(days));
            sub.setUpdatedAt(now);
            studentSubRepository.save(sub);

            order.setStatus("PAID");
            if (paymentReference != null && !paymentReference.isBlank()) {
                order.setReferenceId(order.getReferenceId() + ":" + paymentReference.trim());
            }
            order = orderRepository.save(order);
        }

        return new CheckoutOrderDto(
                order.getOrderId(),
                order.getProductCode(),
                pkg.name(),
                days,
                order.getAmount(),
                method,
                order.getStatus(),
                "INV-" + order.getOrderId().substring(0, Math.min(8, order.getOrderId().length())).toUpperCase(),
                order.getCreatedAt()
        );
    }

    private void requireCompanyProductActive(Long companyId, String productCode) {
        if (!isCompanyProductActive(companyId, productCode)) {
            throw new AccessDeniedException(
                    "Company " + companyId + " does not have an active subscription for product: " + productCode);
        }
    }

    private StudentSubscription findOrCreateStudentSub(String userId, Long companyId, String productCode, LocalDateTime now) {
        return studentSubRepository.findByUserIdAndCompanyIdAndProductCodeIgnoreCase(userId, companyId, productCode)
                .orElseGet(() -> StudentSubscription.builder()
                        .userId(userId)
                        .companyId(companyId)
                        .productCode(productCode)
                        .activePackage(SubscriptionPackage.NONE)
                        .status(SubscriptionStatus.ACTIVE)
                        .purchasedItemIds(new LinkedHashSet<>())
                        .createdAt(now)
                        .updatedAt(now)
                        .build());
    }

    private void recordOrder(String userId, Long companyId, String subscriptionType, String productCode,
                             String referenceId, BigDecimal amount, LocalDateTime now) {
        orderRepository.save(PurchaseOrder.builder()
                .userId(userId)
                .companyId(companyId)
                .subscriptionType(subscriptionType)
                .productCode(productCode)
                .referenceId(referenceId)
                .amount(amount != null ? amount : BigDecimal.ZERO)
                .status("COMPLETED")
                .createdAt(now)
                .build());
    }

    @Override
    public int cancelAllByCompany(Long companyId) {
        LocalDateTime now = LocalDateTime.now();
        int cancelled = 0;
        for (CompanySubscription sub : companySubRepository.findByCompanyId(companyId)) {
            if (sub.getStatus() == SubscriptionStatus.ACTIVE) {
                sub.setStatus(SubscriptionStatus.CANCELLED);
                sub.setUpdatedAt(now);
                companySubRepository.save(sub);
                cancelled++;
            }
        }
        for (StudentSubscription sub : studentSubRepository.findByCompanyId(companyId)) {
            if (sub.getStatus() == SubscriptionStatus.ACTIVE) {
                sub.setStatus(SubscriptionStatus.CANCELLED);
                sub.setUpdatedAt(now);
                studentSubRepository.save(sub);
                cancelled++;
            }
        }
        return cancelled;
    }

    private CompanySubscriptionDto toCompanyDto(CompanySubscription sub) {
        return new CompanySubscriptionDto(
                sub.getSubscriptionId(), sub.getCompanyId(), sub.getProductCode(),
                sub.getStatus(), sub.getStartDate(), sub.getEndDate(),
                sub.getCreatedAt(), sub.getUpdatedAt());
    }

    private StudentSubscriptionDto toStudentDto(StudentSubscription sub) {
        Set<String> items = sub.getPurchasedItemIds() != null
                ? Collections.unmodifiableSet(new LinkedHashSet<>(sub.getPurchasedItemIds()))
                : Collections.emptySet();
        return new StudentSubscriptionDto(
                sub.getSubscriptionId(), sub.getUserId(), sub.getCompanyId(), sub.getProductCode(),
                sub.getActivePackage(), sub.getStatus(), sub.getPackageStartDate(), sub.getPackageEndDate(),
                items, sub.getCreatedAt(), sub.getUpdatedAt());
    }
}
