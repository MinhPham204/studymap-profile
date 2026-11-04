package com.techmap.profileservice.messaging;

import com.techmap.profileservice.dto.message.SubscriptionExpiredEvent;
import com.techmap.profileservice.service.SubscriptionExpiredEmailDeliveryService;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class SubscriptionExpiredEmailListener {
    private final SubscriptionExpiredEmailDeliveryService deliveryService;

    @RabbitListener(queues = "${payment.events.queue:profile-payment-events}")
    public void onSubscriptionExpired(SubscriptionExpiredEvent event) {
        deliveryService.deliver(event);
    }
}
