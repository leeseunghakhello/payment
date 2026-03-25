package org.example.toss_payment.core.exception;

import org.example.toss_payment.core.api.ApiResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class GlobalExceptionHandler {
 
    @ExceptionHandler(WebException.class)
    public ResponseEntity<ApiResponse<Object>> handleWebException(WebException ex) {
        ApiResponse<Object> response = new ApiResponse<>(
            ex.getErrorCode().getCode(),
            ex.getData(),
            ex.getErrorDescription(),
            ex.getErrorCode().getMessage()
        );
        return ResponseEntity.status(ex.getErrorCode().getStatus()).body(response);
    }
 
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<String>> handleWebException(MethodArgumentNotValidException ex) {

        String errorMessage = ex.getBindingResult().getFieldErrors().stream()
                .findFirst()
                .map(FieldError::getDefaultMessage)
                .orElse("유효성 검증 실패");

        ApiResponse<String> response = new ApiResponse<>(
                HttpStatus.BAD_REQUEST.value(),
                null,
                "유효성 검증 실패",    // message
                errorMessage           // description: 단일 에러 메시지만
        );
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
    }

}
