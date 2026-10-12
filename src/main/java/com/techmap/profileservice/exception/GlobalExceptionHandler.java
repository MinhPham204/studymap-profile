package com.techmap.profileservice.exception;

import com.techmap.profileservice.dto.ApiResponse;
import jakarta.validation.ConstraintViolation;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.support.DefaultMessageSourceResolvable;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authorization.AuthorizationDeniedException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;

import java.nio.file.AccessDeniedException;
import java.util.Map;
import java.util.Objects;

@ControllerAdvice
@Slf4j
public class GlobalExceptionHandler {
    private static final String MIN_ATTRIBUTE = "min";
    /*
    * This method is address all exceptions
    * */
    @ExceptionHandler(value = Exception.class)
    ResponseEntity<ApiResponse<Object>> handlingRuntimeException(RuntimeException exception) {
        log.info(exception.getMessage());
        ApiResponse<Object> apiResponse = ApiResponse.builder()
                .code(ErrorCode.UNCATEGORIZED_EXCEPTION.getCode())
                .message(ErrorCode.UNCATEGORIZED_EXCEPTION.getMessage())
                .build();
        return ResponseEntity.badRequest().body(apiResponse);
    }
    /*
     * This method is address for customize exception.
     * */
    @ExceptionHandler(value = AppException.class)
    ResponseEntity<ApiResponse<Object>> handlingAppException(AppException exception) {
        ErrorCode errorCode = exception.getErrorCode();
        ApiResponse<Object> apiResponse = ApiResponse.builder().code(errorCode.getCode())
                        .message(errorCode.getMessage())
                                .build();
        return ResponseEntity.status(errorCode.getStatusCode()).body(apiResponse);
    }

    /*
    * This handler is handle method argument in controller. It must be valid with validator.
    * */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<Object>> handleValidationException(MethodArgumentNotValidException ex) {
        ApiResponse<Object> apiResponse = new ApiResponse<Object>();
        apiResponse.setCode(ErrorCode.METHOD_ARGUMENT_NOT_VALID.getCode());

        //address message
        String defaultMessage = ErrorCode.METHOD_ARGUMENT_NOT_VALID.getMessage();
        FieldError fieldError = ex.getFieldError();
        if(fieldError == null){  //Cannot catch the error
            apiResponse.setMessage(defaultMessage);
            return ResponseEntity.badRequest().body(apiResponse);
        }

        //custom message return to client.
        String errorMessage = ex.getBindingResult()
                .getFieldErrors()
                .stream()
                .map(DefaultMessageSourceResolvable::getDefaultMessage)
                .toList()
                .toString();
        errorMessage = errorMessage.isBlank() ? defaultMessage : errorMessage;
        apiResponse.setMessage(errorMessage);
        return ResponseEntity.badRequest().body(apiResponse);
    }

    /*
     * This handler is handle authorization (has hasAnyAuthority)
     * */
    @ExceptionHandler(AuthorizationDeniedException.class)
    public ResponseEntity<ApiResponse<Object>> AccessDeniedException(AuthorizationDeniedException exception) {
        return  ResponseEntity.status(403).body(ApiResponse.builder()
                .code(ErrorCode.ACCESS_DENIED.getCode())
                .message(ErrorCode.ACCESS_DENIED.getMessage())
                .build());
    }
}
