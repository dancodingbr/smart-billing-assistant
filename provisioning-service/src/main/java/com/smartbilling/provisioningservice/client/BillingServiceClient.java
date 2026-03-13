package com.smartbilling.provisioningservice.client;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import java.util.Map;
import java.util.UUID;

@Component
public class BillingServiceClient {

    private final RestTemplate restTemplate;
    private final String billingServiceUrl;

    public BillingServiceClient(RestTemplate internalRestTemplate,
                                @Value("${billing.service.url}") String billingServiceUrl) {
        this.restTemplate = internalRestTemplate;
        this.billingServiceUrl = billingServiceUrl;
    }

    public boolean isDelinquent(UUID customerId) {
        String url = billingServiceUrl + "/api/v1/billing/customers/" + customerId + "/status";
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> response = restTemplate.getForObject(url, Map.class);
            if (response == null) return false;
            Object delinquent = response.get("delinquent");
            return Boolean.TRUE.equals(delinquent);
        } catch (HttpClientErrorException.NotFound e) {
            return false;
        }
    }
}
