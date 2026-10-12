package com.techmap.profileservice.dto.request;

import lombok.Getter;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
public class BulkUserRequest {
    private List<String> userIds;
}
