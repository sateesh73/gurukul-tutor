package com.gurukul.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Component;

/**
 * Security helper enforcing strict TEACHER-only access for quiz authoring mutations,
 * independent of RoleHierarchy inheritance.
 */
@Component("quizSecurity")
public class QuizSecurityService {

    public boolean isTeacher(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return false;
        }
        return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch("ROLE_TEACHER"::equals);
    }
}
