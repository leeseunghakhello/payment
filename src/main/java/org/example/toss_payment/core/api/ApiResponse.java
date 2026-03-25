package org.example.toss_payment.core.api;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ApiResponse<T> {

    private int code; // 응답코드
    private T data; // 데이터 (성공 시 반환되는 객체 / 실패 시는 개발자 에러 메시지)
    private String message; // 웹사용자에게 보여주는 안내문
    private String description; // 오류 원인 상세설명

    public static <T> ApiResponse<T> success(T data) {
        return new ApiResponse<>(ErrorCode.SUCCESS.getCode(), data, ErrorCode.SUCCESS.getMessage(), null);
    }

    public static <T> ApiResponse<T> fail(T data, ErrorCode errorCode) {
        return new ApiResponse<>(errorCode.getCode(), data, errorCode.getMessage(), null);
    }

}
