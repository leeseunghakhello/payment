package org.example.toss_payment.core.exception;

import lombok.Getter;
import org.example.toss_payment.core.api.ErrorCode;

@Getter
public class WebException extends RuntimeException {
    private ErrorCode errorCode;
    private String errorDescription;
    private Object data;

    public WebException(ErrorCode errorCode) {
        this.errorCode = errorCode;
    }

    public WebException(ErrorCode errorCode, String errorDescription) {
        this.errorCode = errorCode;
        this.errorDescription = errorDescription;
    }

    public WebException(ErrorCode errorCode, String errorDescription, Object data) {
        this.errorCode = errorCode;
        this.errorDescription = errorDescription;
        this.data = data;
    }

}