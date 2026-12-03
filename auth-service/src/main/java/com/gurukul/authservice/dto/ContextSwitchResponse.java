package com.gurukul.authservice.dto;

import com.gurukul.authservice.user.Access;

public record ContextSwitchResponse(
        Long homeCompanyId,
        Long activeCompanyId,
        String companyName,
        String companyCode,
        Access effectiveAccess,
        boolean switched
) {
}
