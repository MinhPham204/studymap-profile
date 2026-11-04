package com.techmap.profileservice.repository;

public interface IEmailService {
    void sendHtmlEmail(String to, String subject, String htmlContent);
    void sendHtmlEmailNow(String to, String subject, String htmlContent);
}
