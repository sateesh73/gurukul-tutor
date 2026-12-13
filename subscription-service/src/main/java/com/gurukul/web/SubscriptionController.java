package com.gurukul.web;

import com.gurukul.dto.AccessCheckResponse;
import com.gurukul.dto.CheckoutOrderDto;
import com.gurukul.dto.CompanySubscriptionDto;
import com.gurukul.dto.CreateCheckoutRequest;
import com.gurukul.dto.EnrollCompanyProductRequest;
import com.gurukul.dto.PurchaseOrderDto;
import com.gurukul.dto.StudentPurchaseItemRequest;
import com.gurukul.dto.StudentSubscribePackageRequest;
import com.gurukul.dto.StudentSubscriptionDto;
import com.gurukul.dto.SubscriptionPackage;
import com.gurukul.security.UserContext;
import com.gurukul.subscription.SubscriptionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * REST controller for B2B Company Product Subscriptions and B2C Student Subscriptions.
 * Gurukul Admin manages platform-wide subscriptions; Companies enroll in products;
 * Students subscribe to packages or purchase items under products their company acquired.
 */
@RestController
@RequestMapping("/api/v1/subscriptions")
@RequiredArgsConstructor
@Validated
public class SubscriptionController {

    private final SubscriptionService subscriptionService;

    // --- Company (B2B) Subscriptions ---

    @PostMapping("/companies/enroll")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<CompanySubscriptionDto> enrollCompanyProduct(
            Authentication authentication,
            @Valid @RequestBody EnrollCompanyProductRequest request) {
        Long companyId = UserContext.requireCompanyId(authentication);
        String userId = UserContext.extractUserId(authentication);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(subscriptionService.enrollCompanyProduct(companyId, userId, request));
    }

    @DeleteMapping("/companies/products/{productCode}")
    @PreAuthorize("@subSecurity.isGurukulAdmin(authentication)")
    public ResponseEntity<CompanySubscriptionDto> cancelCompanyProduct(
            Authentication authentication,
            @PathVariable String productCode) {
        Long companyId = UserContext.requireCompanyId(authentication);
        return ResponseEntity.ok(subscriptionService.cancelCompanyProduct(companyId, productCode));
    }

    @DeleteMapping("/admin/companies/{companyId}/products/{productCode}")
    @PreAuthorize("@subSecurity.isGurukulAdmin(authentication)")
    public ResponseEntity<CompanySubscriptionDto> adminCancelCompanyProduct(
            @PathVariable Long companyId,
            @PathVariable String productCode) {
        return ResponseEntity.ok(subscriptionService.cancelCompanyProduct(companyId, productCode));
    }

    @GetMapping("/admin/companies/{companyId}")
    @PreAuthorize("@subSecurity.isGurukulAdmin(authentication)")
    public ResponseEntity<List<CompanySubscriptionDto>> adminGetCompanySubscriptions(
            @PathVariable Long companyId) {
        return ResponseEntity.ok(subscriptionService.getCompanySubscriptions(companyId));
    }

    @GetMapping("/companies/me")
    public ResponseEntity<List<CompanySubscriptionDto>> getMyCompanySubscriptions(Authentication authentication) {
        return ResponseEntity.ok(subscriptionService.getCompanySubscriptions(
                UserContext.requireCompanyId(authentication)));
    }

    @GetMapping("/companies/me/products/{productCode}/active")
    public ResponseEntity<Map<String, Object>> isMyCompanyProductActive(
            Authentication authentication,
            @PathVariable String productCode) {
        Long companyId = UserContext.requireCompanyId(authentication);
        boolean active = subscriptionService.isCompanyProductActive(companyId, productCode);
        return ResponseEntity.ok(Map.of(
                "companyId", companyId,
                "productCode", productCode.toUpperCase(),
                "active", active));
    }

    // --- Student (B2C) Subscriptions ---

    @PostMapping("/students/packages")
    public ResponseEntity<StudentSubscriptionDto> subscribeStudentPackage(
            Authentication authentication,
            @Valid @RequestBody StudentSubscribePackageRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(subscriptionService.subscribeStudentPackage(
                        UserContext.extractUserId(authentication),
                        UserContext.requireCompanyId(authentication),
                        request));
    }

    @PostMapping("/students/items")
    public ResponseEntity<StudentSubscriptionDto> purchaseStudentItem(
            Authentication authentication,
            @Valid @RequestBody StudentPurchaseItemRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(subscriptionService.purchaseStudentItem(
                        UserContext.extractUserId(authentication),
                        UserContext.requireCompanyId(authentication),
                        request));
    }

    @DeleteMapping("/students/products/{productCode}/package")
    public ResponseEntity<StudentSubscriptionDto> cancelStudentPackage(
            Authentication authentication,
            @PathVariable String productCode) {
        return ResponseEntity.ok(subscriptionService.cancelStudentPackage(
                UserContext.extractUserId(authentication),
                UserContext.requireCompanyId(authentication),
                productCode));
    }

    @GetMapping("/students/me")
    public ResponseEntity<List<StudentSubscriptionDto>> getMyStudentSubscriptions(Authentication authentication) {
        return ResponseEntity.ok(subscriptionService.getStudentSubscriptions(
                UserContext.extractUserId(authentication),
                UserContext.requireCompanyId(authentication)));
    }

    @GetMapping("/students/me/products/{productCode}/items/{itemId}/access")
    public ResponseEntity<AccessCheckResponse> checkStudentItemAccess(
            Authentication authentication,
            @PathVariable String productCode,
            @PathVariable String itemId,
            @RequestParam(defaultValue = "NONE") SubscriptionPackage itemPackage) {
        boolean hasAccess = subscriptionService.hasStudentItemAccess(
                UserContext.extractUserId(authentication),
                UserContext.requireCompanyId(authentication),
                productCode,
                itemId,
                itemPackage);
        return ResponseEntity.ok(new AccessCheckResponse(productCode.toUpperCase(), itemId, hasAccess));
    }

    @GetMapping("/me/orders")
    public ResponseEntity<List<PurchaseOrderDto>> getMyOrders(Authentication authentication) {
        return ResponseEntity.ok(subscriptionService.getMyOrders(
                UserContext.extractUserId(authentication),
                UserContext.requireCompanyId(authentication)));
    }

    @PostMapping("/checkout")
    public ResponseEntity<CheckoutOrderDto> createCheckout(
            Authentication authentication,
            @Valid @RequestBody CreateCheckoutRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(subscriptionService.createCheckout(
                UserContext.extractUserId(authentication),
                UserContext.requireCompanyId(authentication),
                request));
    }

    @PostMapping("/checkout/{orderId}/confirm")
    public ResponseEntity<CheckoutOrderDto> confirmCheckout(
            Authentication authentication,
            @PathVariable String orderId,
            @RequestBody(required = false) Map<String, String> body) {
        String ref = body != null ? body.get("paymentReference") : null;
        return ResponseEntity.ok(subscriptionService.confirmCheckout(
                UserContext.extractUserId(authentication),
                UserContext.requireCompanyId(authentication),
                orderId,
                ref));
    }
}
