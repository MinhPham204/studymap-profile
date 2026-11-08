package com.techmap.profileservice.messaging;

import com.techmap.profileservice.service.user.AdminAuditEventProjector;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import java.util.Map;

@Component
@RequiredArgsConstructor
public class AdminAuditEventListener {
    private final AdminAuditEventProjector projector;

    @RabbitListener(queues = "profile-admin-audit-events")
    public void onAdminAuditEvent(Map<String, Object> event) {
        projector.project(event);
    }
}
