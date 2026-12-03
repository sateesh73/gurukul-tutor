package com.gurukul.authservice.dto;

import com.gurukul.authservice.user.Access;
import jakarta.validation.constraints.NotNull;

public record ContextSwitchRequest(
        @NotNull(message = "Company ID is required")
        Long companyId,

        Access targetAccess
) {
    public ContextSwitchRequest(Long companyId) {
        this(companyId, null);
    }
}
