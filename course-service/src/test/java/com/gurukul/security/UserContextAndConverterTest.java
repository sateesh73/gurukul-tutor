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
    @DisplayName("UserContext should resolve userId, companyId, and staff/admin roles")
    void shouldResolveContext() {
        assertThat(UserContext.extractUserId(null)).isNull();
        assertThat(UserContext.extractCompanyId(null)).isNull();
        assertThat(UserContext.hasStaffRole(null)).isFalse();
        assertThat(UserContext.isAdminOrAssociate(null)).isFalse();

        Authentication plain = new UsernamePasswordAuthenticationToken("user-plain", "pass");
        assertThat(UserContext.extractUserId(plain)).isEqualTo("user-plain");
        assertThat(UserContext.extractCompanyId(plain)).isNull();
        assertThatThrownBy(() -> UserContext.requireCompanyId(plain))
                .isInstanceOf(AccessDeniedException.class);

        Jwt jwt = new Jwt("tok", Instant.now(), Instant.now().plusSeconds(60),
                Map.of("alg", "RS256"), Map.of("sub", "sub-1", "company_id", 1L));
        JwtAuthenticationToken customAuth = new JwtAuthenticationToken(
                "teacher1", jwt, List.of(new SimpleGrantedAuthority("ROLE_TEACHER")), jwt.getClaims());
        assertThat(UserContext.extractUserId(customAuth)).isEqualTo("sub-1");
        assertThat(UserContext.requireCompanyId(customAuth)).isEqualTo(1L);
        assertThat(UserContext.hasStaffRole(customAuth)).isTrue();
        assertThat(UserContext.isAdminOrAssociate(customAuth)).isFalse();

        assertThat(customAuth.getPassword()).isNull();
        assertThat(customAuth.isAccountNonExpired()).isTrue();
        assertThat(customAuth.isAccountNonLocked()).isTrue();
        assertThat(customAuth.isCredentialsNonExpired()).isTrue();
        assertThat(customAuth.isEnabled()).isTrue();
        assertThat(customAuth.getUsername()).isEqualTo("teacher1");
        assertThat(customAuth.getCredentials()).isEqualTo(jwt);

        Jwt strJwt = new Jwt("tok", Instant.now(), Instant.now().plusSeconds(60),
                Map.of("alg", "RS256"), Map.of("sub", "sub-2", "companyId", "42"));
        Authentication principalAuth = new UsernamePasswordAuthenticationToken(
                strJwt, null, List.of(new SimpleGrantedAuthority("ROLE_ASSOCIATE")));
        assertThat(UserContext.extractCompanyId(principalAuth)).isEqualTo(42L);
        assertThat(UserContext.isAdminOrAssociate(principalAuth)).isTrue();

        Jwt badJwt = new Jwt("tok", Instant.now(), Instant.now().plusSeconds(60),
                Map.of("alg", "RS256"), Map.of("sub", "sub-3", "company_id", "abc"));
        assertThat(UserContext.extractCompanyId(new UsernamePasswordAuthenticationToken(badJwt, null))).isNull();
    }

    @Test
    @DisplayName("JwtAuthenticationConverter should extract all role claim formats")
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
                                "course-service", Map.of("roles", List.of("ADMIN")),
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
                        "ROLE_STUDENT", "ROLE_ASSOCIATE", "ROLE_TEMP");
    }
}
