package org.example.toss_payment.core.api;


import lombok.AllArgsConstructor;
import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
@AllArgsConstructor
public enum ErrorCode {

    // 성공 코드
    SUCCESS(2000, HttpStatus.OK, "요청이 성공적으로 처리되었습니다."),
    CREATED(2001, HttpStatus.CREATED, "리소스가 성공적으로 생성되었습니다."),
    ACCEPTED(2002, HttpStatus.ACCEPTED, "요청이 접수되었습니다."),

    // 클라이언트 오류 (4000)
    BAD_REQUEST(4000, HttpStatus.BAD_REQUEST, "잘못된 요청입니다."),
    NO_AUTHENTICATION(4001, HttpStatus.FORBIDDEN, "접근 권한이 없습니다."),
    INVALID_INPUT(4002, HttpStatus.BAD_REQUEST, "입력값이 유효하지 않습니다."),
    NOT_FOUND(4003, HttpStatus.NOT_FOUND, "리소스를 찾을 수 없습니다."),
    CONFLICT(4004, HttpStatus.CONFLICT, "데이터 충돌이 발생했습니다."),
    TOKEN_EXPIRED(4005, HttpStatus.UNAUTHORIZED, "토큰이 만료되었습니다."),
    AUTHENTICATION_FAIL(4006, HttpStatus.UNAUTHORIZED, "인증이 실패했습니다."),
    INVALID_ROLE(4007, HttpStatus.BAD_REQUEST, "역할이 유효하지 않습니다."),
    VALIDATION_ERROR(4008, HttpStatus.BAD_REQUEST, "검증 예외가 발생했습니다."),
    INVALID_OR_TOKEN_EXPIRED(4009, HttpStatus.UNAUTHORIZED, "토큰이 만료되었습니다."),
    POINT_NOT_ENOUGH(4010, HttpStatus.BAD_REQUEST, "포인트가 부족합니다."),
    HIDDEN_CONTENT(4011, HttpStatus.BAD_REQUEST, "비노출 처리된 게시물입니다."),
    CURRENT_PASSWORD_REUSED(4012, HttpStatus.BAD_REQUEST, "현재 비밀번호와 같습니다."),
    DUPLICATE_REQUEST(4013, HttpStatus.BAD_REQUEST, "중복 요청입니다."),


    // 서버 오류 (5000)
    INTERNAL_SERVER_ERROR(5000, HttpStatus.INTERNAL_SERVER_ERROR, "서버 내부 오류가 발생했습니다."),
    DATABASE_ERROR(5001, HttpStatus.INTERNAL_SERVER_ERROR, "데이터베이스 오류가 발생했습니다."),
    SERVICE_UNAVAILABLE(5002, HttpStatus.SERVICE_UNAVAILABLE, "서비스를 사용할 수 없습니다."),

    // 사용자 입력 오류 (8000)
    NO_FILE(8000, HttpStatus.BAD_REQUEST, "파일이 첨부되지 않았습니다.");

    private final int code;
    private final HttpStatus status;
    private final String message;
}
