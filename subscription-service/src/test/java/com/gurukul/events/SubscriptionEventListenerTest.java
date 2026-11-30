package com.gurukul.events;

import com.gurukul.subscription.SubscriptionService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SubscriptionEventListenerTest {

    @Mock
    private SubscriptionService subscriptionService;

    @Test
    void onCompanyDeletedShouldCancelAllActiveCompanySubscriptions() {
        when(subscriptionService.cancelAllByCompany(2L)).thenReturn(2);

        SubscriptionEventListener listener = new SubscriptionEventListener(subscriptionService, new ObjectMapper());
        listener.onCompanyDeleted("{\"eventType\":\"CompanyDeleted\",\"companyId\":2}");

        verify(subscriptionService).cancelAllByCompany(2L);
    }

    @Test
    void onCompanyDeletedShouldRejectMalformedJsonAndPropagateServiceErrors() {
        SubscriptionEventListener listener = new SubscriptionEventListener(subscriptionService, new ObjectMapper());

        assertThatThrownBy(() -> listener.onCompanyDeleted("{malformed-json"))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class);

        assertThatThrownBy(() -> listener.onCompanyDeleted("{\"eventType\":\"CompanyDeleted\"}"))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class);

        when(subscriptionService.cancelAllByCompany(9L)).thenThrow(new IllegalStateException("Mongo unavailable"));
        assertThatThrownBy(() -> listener.onCompanyDeleted("{\"companyId\":9}"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Mongo unavailable");
    }
}
