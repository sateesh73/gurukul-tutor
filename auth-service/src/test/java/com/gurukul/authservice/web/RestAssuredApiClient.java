package com.gurukul.authservice.web;

import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;

/**
 * Common package-protected REST Assured client for auth-service API functional tests.
 */
class RestAssuredApiClient {

    private final int port;

    RestAssuredApiClient(int port) {
        this.port = port;
    }

    static String tokenFor(String username, long companyId, String... roles) {
        String raw = username + "|" + companyId + "|" + String.join(",", roles);
        String encoded = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(raw.getBytes(StandardCharsets.UTF_8));
        return "test-jwt." + encoded;
    }

    Response get(String path) {
        return baseSpec(null, Map.of()).get(path);
    }

    Response get(String path, String token) {
        return baseSpec(token, Map.of()).get(path);
    }

    Response get(String path, String token, Map<String, String> headers) {
        return baseSpec(token, headers).get(path);
    }

    Response post(String path, Object body, String token) {
        return baseSpec(token, Map.of()).body(body).post(path);
    }

    Response put(String path, Object body, String token) {
        return baseSpec(token, Map.of()).body(body).put(path);
    }

    Response delete(String path, String token) {
        return baseSpec(token, Map.of()).delete(path);
    }

    private RequestSpecification baseSpec(String token, Map<String, String> headers) {
        RequestSpecification spec = RestAssured.given()
                .baseUri("http://localhost")
                .port(port)
                .contentType(ContentType.JSON)
                .accept(ContentType.JSON);
        if (token != null && !token.isBlank()) {
            spec.header("Authorization", "Bearer " + token);
        }
        if (headers != null && !headers.isEmpty()) {
            spec.headers(headers);
        }
        return spec;
    }
}
