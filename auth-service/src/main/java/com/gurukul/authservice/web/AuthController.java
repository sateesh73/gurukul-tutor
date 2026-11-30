package com.gurukul.authservice.web;

import com.gurukul.authservice.dto.UserDto;
import com.gurukul.authservice.exception.ResourceNotFoundException;
import com.gurukul.authservice.security.JwtUtils;
import com.gurukul.authservice.security.UserContext;
import com.gurukul.authservice.user.UserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    private final UserService userService;

    @GetMapping("/me")
    public ResponseEntity<UserDto> getMe(Authentication authentication) {
        log.debug("GET /api/v1/auth/me called for principal={}", authentication != null ? authentication.getName() : null);

        if (authentication != null && authentication.isAuthenticated()) {
            String preferredUsername = JwtUtils.getClaimAsString("preferred_username");
            if (StringUtils.hasText(preferredUsername)) {
                try {
                    return ResponseEntity.ok(userService.findByUsernameIgnoreCase(preferredUsername));
                } catch (ResourceNotFoundException ignored) {
                }
            }

            String name = authentication.getName();
            if (StringUtils.hasText(name) && !name.equalsIgnoreCase(preferredUsername)) {
                try {
                    return ResponseEntity.ok(userService.findByUsernameIgnoreCase(name));
                } catch (ResourceNotFoundException ignored) {
                }
            }

            String email = UserContext.getEmail();
            if (StringUtils.hasText(email)) {
                try {
                    return ResponseEntity.ok(userService.findByEmail(email));
                } catch (ResourceNotFoundException ignored) {
                }
            }
        }

        throw new ResourceNotFoundException("Authenticated user details not found in database. Please ensure user account exists.");
    }
}
