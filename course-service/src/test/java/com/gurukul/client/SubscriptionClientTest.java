package com.gurukul.client;

import com.gurukul.dto.SubscriptionPackage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class SubscriptionClientTest {

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private void setJwtInContext(String tokenValue) {
        Jwt jwt = Jwt.withTokenValue(tokenValue)
                .header("alg", "RS256")
                .subject("user-1")
                .claim("company_id", 2L)
                .build();
        SecurityContextHolder.getContext()
                .setAuthentication(new TestingAuthenticationToken(jwt, jwt));
    }

    @Test
    void requireCompanyCourseProductActiveShouldPassWhenActiveAndDenyWhenInactive() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        SubscriptionClient client = new SubscriptionClient(builder, "http://subscription-service:8042", true);

        setJwtInContext("jwt-token-123");
        server.expect(requestTo("http://subscription-service:8042/api/v1/subscriptions/companies/me/products/COURSE/active"))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer jwt-token-123"))
                .andRespond(withSuccess("{\"companyId\":2,\"productCode\":\"COURSE\",\"active\":true}", MediaType.APPLICATION_JSON));

        assertThatCode(client::requireCompanyCourseProductActive).doesNotThrowAnyException();
        server.verify();

        server.reset();
        server.expect(requestTo("http://subscription-service:8042/api/v1/subscriptions/companies/me/products/COURSE/active"))
                .andRespond(withSuccess("{\"companyId\":2,\"productCode\":\"COURSE\",\"active\":false}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(client::requireCompanyCourseProductActive)
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("active COURSE product subscription");
    }

    @Test
    void requireStudentCourseAccessShouldForwardPackageAndCheckAccess() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        SubscriptionClient client = new SubscriptionClient(builder, "http://subscription-service:8042", true);

        setJwtInContext("stu-jwt-456");
        server.expect(requestTo("http://subscription-service:8042/api/v1/subscriptions/students/me/products/COURSE/items/c1/access?itemPackage=GOLD"))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer stu-jwt-456"))
                .andRespond(withSuccess("{\"productCode\":\"COURSE\",\"itemId\":\"c1\",\"hasAccess\":true}", MediaType.APPLICATION_JSON));

        assertThatCode(() -> client.requireStudentCourseAccess("c1", SubscriptionPackage.GOLD))
                .doesNotThrowAnyException();
        server.verify();
    }

    @Test
    void shouldFailClosedWhenEnforcementEnabledAndJwtTokenMissing() {
        RestClient.Builder builder = RestClient.builder();
        SubscriptionClient client = new SubscriptionClient(builder, "http://subscription-service:8042", true);
        SecurityContextHolder.clearContext();

        assertThatThrownBy(client::requireCompanyCourseProductActive)
                .isInstanceOf(AccessDeniedException.class);

        assertThatThrownBy(() -> client.requireStudentCourseAccess("c1", SubscriptionPackage.GOLD))
                .isInstanceOf(AccessDeniedException.class);
    }
}
