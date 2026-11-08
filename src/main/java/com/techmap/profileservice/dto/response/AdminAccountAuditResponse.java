package com.techmap.profileservice.dto.response;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Builder
public class AdminAccountAuditResponse {
    private String actorUserId;
    private String targetUserId;
    private String action;
    private String previousStatus;
    private String resultingStatus;
    private String outcome;
    private String failureCode;
    private LocalDateTime createdAt;
}
