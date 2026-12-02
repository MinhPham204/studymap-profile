package com.techmap.profileservice.exception;

import lombok.Getter;
import org.springframework.boot.autoconfigure.graphql.GraphQlProperties;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;

/*
 * Error start with 1 is error for all roadmap services.
 * */
@Getter
public enum ErrorCode {
    UNCATEGORIZED_EXCEPTION(9999, "Uncategorized error.", HttpStatus.INTERNAL_SERVER_ERROR),
    ROADMAP_NOT_EXISTED(2001, "Wrong username or password.", HttpStatus.BAD_REQUEST),
    METHOD_ARGUMENT_NOT_VALID(2002, "Email has been exists.", HttpStatus.BAD_REQUEST),
    TOKEN_EXPIRED(2003, "Token has been expired.", HttpStatus.UNAUTHORIZED),
    UNAUTHENTICATED(2004, "Unauthorized", HttpStatus.UNAUTHORIZED),
    LOGOUT_FAIL(2005, "Logout fail", HttpStatus.INTERNAL_SERVER_ERROR),
    USER_NOT_FOUND(2006, "User not found", HttpStatus.BAD_REQUEST),
    EMAIL_EXISTED(2007, "Email already exists", HttpStatus.BAD_REQUEST),
    USERNAME_EXISTED(2008, "Username already exists", HttpStatus.BAD_REQUEST),
    USERNAME_IS_MISSING(2009, "Please enter username", HttpStatus.BAD_REQUEST),
    ACCESS_DENIED(2010, "You do not have access.", HttpStatus.FORBIDDEN),
    OLD_PASSWORD_INCORRECT(2011, "Old password incorrect", HttpStatus.BAD_REQUEST),
    USER_NOT_FOUND_WITH_EMAIL(2012, "User not found with email.", HttpStatus.BAD_REQUEST),
    INVALID_USERNAME_OR_PASSWORD(2013, "Invalid username or password", HttpStatus.BAD_REQUEST),
    TEST_LENGTH_MESSAGE_INVALID(2014, "Message length invalid", HttpStatus.BAD_REQUEST),
    UPDATE_AVATAR_FAILED(2015, "Update avatar failed", HttpStatus.BAD_REQUEST),
    SEND_HTML_EMAIL_FAILED(2016, "Send email failed", HttpStatus.BAD_REQUEST),
    INVITATION_NOT_FOUND(2017, "Invitation not found", HttpStatus.BAD_REQUEST),
    INVITATION_ALREADY_EXISTS(2018, "Invitation already exists", HttpStatus.BAD_REQUEST),
    INVITATION_EXPIRED(2019, "Invitation has expired", HttpStatus.BAD_REQUEST),
    INVITATION_REVOKED(2020, "Invitation has been revoked", HttpStatus.BAD_REQUEST),
    INVITATION_ALREADY_ACCEPTED(2021, "Invitation has already been accepted", HttpStatus.BAD_REQUEST),
    INVITATION_INVALID_ROLE(2022, "Invitation role is invalid", HttpStatus.BAD_REQUEST),
    INVITATION_PENDING(2023, "Invitation is still pending", HttpStatus.BAD_REQUEST),
    ACCOUNT_NOT_FULLY_SETUP(2024, "Account is not fully set up. Please complete your account setup first.", HttpStatus.BAD_REQUEST),
    INVITATION_COMPENSATION_FAILED(2025, "Invitation setup failed and identity cleanup needs attention.", HttpStatus.INTERNAL_SERVER_ERROR),
    ;

    ErrorCode(int code, String message, HttpStatusCode statusCode) {
        this.code = code;
        this.message = message;
        this.statusCode = statusCode;
    }

    public static String getMessageByCode(int code) {
        for (ErrorCode errorCode : ErrorCode.values()) {
            if (errorCode.getCode() == code) {
                return errorCode.getMessage();
            }
        }
        return null;
    }

    private final int code;
    private final String message;
    private final HttpStatusCode statusCode;
}
