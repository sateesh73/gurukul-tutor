package com.gurukul.events;

import com.gurukul.TestcontainersConfiguration;
import com.gurukul.product.ProductService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class ResourceSyncIntegrationTest {

    @Autowired
    private ResourceEventListener listener;

    @Autowired
    private ProductService productService;

    @Test
    void syncsSellableResourceEventIntoSubscriptionProductCatalog() {
        listener.onResourceUpserted("""
                {
                  "resourceId": "res-att-1",
                  "companyId": 1,
                  "productCode": "ATTENDANCE_PRO",
                  "title": "Attendance Sheet Pro",
                  "description": "Automated classroom attendance tracker",
                  "toolType": "ATTENDANCE_SHEET",
                  "subscriptionPackage": "GOLD",
                  "price": "19.00",
                  "sellable": true
                }
                """);

        var synced = productService.getActiveProduct("ATTENDANCE_PRO");
        assertThat(synced.name()).isEqualTo("Attendance Sheet Pro");
        assertThat(synced.monthlyPrice()).isEqualByComparingTo("19.00");
        assertThat(synced.active()).isTrue();
    }
}
