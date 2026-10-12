package com.techmap.profileservice.repository.payment;

import com.techmap.profileservice.config.PaymentFeignConfig;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

@FeignClient(name = "payment-client", url = "${payment.service.url}", configuration = PaymentFeignConfig.class)
public interface PaymentClient {

    @PostMapping("/api/v1/subscriptions/provision-free")
    void provisionFree(@RequestBody ProvisionFreeRequest request);

    record ProvisionFreeRequest(String userId) {}
}
