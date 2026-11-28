package com.gurukul.security;

import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

/**
 * Spring Security SpEL bean for declarative method-level authorization.
 */
@Service("subSecurity")
public class SubscriptionSecurityService {

    public boolean isGurukulAdmin(Authentication authentication) {
        return UserContext.isGurukulAdmin(authentication);
    }
}
