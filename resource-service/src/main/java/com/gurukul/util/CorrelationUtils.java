package com.gurukul.util;

import com.gurukul.security.CorrelationIdFilter;
import org.slf4j.MDC;
import org.springframework.util.StringUtils;

/**
 * Helper for reading the active request correlation ID from SLF4J MDC.
 */
public final class CorrelationUtils {

    private CorrelationUtils() {
    }

    public static String currentOrNone() {
        String corrId = MDC.get(CorrelationIdFilter.MDC_KEY);
        return StringUtils.hasText(corrId) ? corrId : "none";
    }
}
