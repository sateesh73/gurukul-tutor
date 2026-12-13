package com.gurukul.web;

import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;

/**
 * Common package-protected REST Assured client for gatway-service API functional tests.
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

    Response get(String path, String token, Map<String, String> headers) {
        return jsonSpec(token, headers).get(path);
    }

    Response post(String path, Object body, String token, Map<String, String> headers) {
        RequestSpecification spec = jsonSpec(token, headers);
        if (body != null) {
            spec.body(body);
        }
        return spec.post(path);
    }

    private RequestSpecification jsonSpec(String token, Map<String, String> headers) {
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
