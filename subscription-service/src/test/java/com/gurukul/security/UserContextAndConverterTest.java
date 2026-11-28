package com.gurukul.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("UserContext, JwtAuthenticationToken & Converter Unit Tests")
class UserContextAndConverterTest {

    @Test
    @DisplayName("UserContext should extract userId, companyId, and Gurukul Admin status across edge cases")
    void shouldExtractContextCorrectly() {
        assertThat(UserContext.extractUserId(null)).isNull();
        assertThat(UserContext.extractCompanyId(null)).isNull();
        assertThat(UserContext.isGurukulAdmin(null)).isFalse();

        Authentication plainAuth = new UsernamePasswordAuthenticationToken("plain-user", "creds");
        assertThat(UserContext.extractUserId(plainAuth)).isEqualTo("plain-user");
        assertThat(UserContext.extractCompanyId(plainAuth)).isNull();
        assertThatThrownBy(() -> UserContext.requireCompanyId(plainAuth))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> UserContext.requireGurukulAdmin(plainAuth))
                .isInstanceOf(AccessDeniedException.class);

        Jwt jwtNumberCompany = new Jwt("tok", Instant.now(), Instant.now().plusSeconds(60),
                Map.of("alg", "RS256"), Map.of("sub", "uuid-1", "company_id", 1L));
        JwtAuthenticationToken token1 = new JwtAuthenticationToken(
                "admin1", jwtNumberCompany, List.of(new SimpleGrantedAuthority("ROLE_ADMIN")), jwtNumberCompany.getClaims());
        assertThat(UserContext.extractUserId(token1)).isEqualTo("uuid-1");
        assertThat(UserContext.requireCompanyId(token1)).isEqualTo(1L);
        assertThat(UserContext.isGurukulAdmin(token1)).isTrue();
        UserContext.requireGurukulAdmin(token1);

        // UserDetails methods on JwtAuthenticationToken
        assertThat(token1.getPassword()).isNull();
        assertThat(token1.isAccountNonExpired()).isTrue();
        assertThat(token1.isAccountNonLocked()).isTrue();
        assertThat(token1.isCredentialsNonExpired()).isTrue();
        assertThat(token1.isEnabled()).isTrue();
        assertThat(token1.getUsername()).isEqualTo("admin1");
        assertThat(token1.getCredentials()).isEqualTo(jwtNumberCompany);

        // String companyId fallback & invalid string
        Jwt jwtStringCompany = new Jwt("tok", Instant.now(), Instant.now().plusSeconds(60),
                Map.of("alg", "RS256"), Map.of("sub", "uuid-2", "companyId", "2"));
        Authentication principalJwt = new UsernamePasswordAuthenticationToken(
                jwtStringCompany, null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));
        assertThat(UserContext.extractUserId(principalJwt)).isEqualTo("uuid-2");
        assertThat(UserContext.extractCompanyId(principalJwt)).isEqualTo(2L);
        assertThat(UserContext.isGurukulAdmin(principalJwt)).isFalse();

        Jwt jwtBadCompany = new Jwt("tok", Instant.now(), Instant.now().plusSeconds(60),
                Map.of("alg", "RS256"), Map.of("sub", "uuid-3", "company_id", "not-a-number"));
        Authentication badCompAuth = new UsernamePasswordAuthenticationToken(jwtBadCompany, null);
        assertThat(UserContext.extractCompanyId(badCompAuth)).isNull();
    }

    @Test
    @DisplayName("JwtAuthenticationConverter should extract all role claim formats and handle null/blank")
    void shouldConvertJwtClaims() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        assertThat(converter.convert(null)).isNull();

        Jwt jwt = new Jwt("tok", Instant.now(), Instant.now().plusSeconds(60),
                Map.of("alg", "RS256"),
                Map.of(
                        "sub", "sub-123",
                        "roles", List.of("ROLE_ADMIN", ""),
                        "authorities", List.of("TEACHER"),
                        "claims", List.of("STUDENT"),
                        "realm_access", Map.of("roles", List.of("ASSOCIATE")),
                        "resource_access", Map.of(
                                "subscription-service", Map.of("roles", List.of("GURUKUL_ADMIN")),
                                "other", List.of("TEMP")
                        )
                ));

        var auth = converter.convert(jwt);
        assertThat(auth).isNotNull();
        assertThat(auth.getName()).isEqualTo("sub-123");
        assertThat(auth.getAuthorities())
                .extracting(GrantedAuthority::getAuthority)
                .containsExactlyInAnyOrder(
                        "ROLE_ADMIN", "ROLE_USER", "ROLE_TEACHER",
                        "ROLE_STUDENT", "ROLE_ASSOCIATE", "ROLE_GURUKUL_ADMIN", "ROLE_TEMP");
    }
}
