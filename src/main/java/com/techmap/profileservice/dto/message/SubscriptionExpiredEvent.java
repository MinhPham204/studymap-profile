package com.techmap.profileservice.dto.message;

public record SubscriptionExpiredEvent(String eventId, String userId, String subscriptionId,
                                       String periodEnd, String expiredAt, String planType) {
}
