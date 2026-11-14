package com.techmap.profileservice.controller;

import com.techmap.profileservice.dto.ApiResponse;
import com.techmap.profileservice.repository.IEmailService;
import com.techmap.profileservice.service.EmailService;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/email")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class EmailController {
    IEmailService emailService;

    @PostMapping("/test")
    public ApiResponse<Void> sendEmail(){
        emailService.sendHtmlEmail(
                "n22dccn154@student.ptithcm.edu.vn",
                "Test Mail",
                "\"<html><body><img src='cid:identifier1234'></body></html>\""
        );
        return ApiResponse.<Void>builder()
                .message("Success")
                .build();
    }
}
