package com.aivle.bookapp.exception;

/**
 * 외부 API 에 연결하지 못했을 때 던지는 예외 (연결 거부, 주소 찾기 실패, 연결 시간 초과)
 *
 * 요청이 외부 API 에 닿지 않았으므로 과금이 없습니다. 응답은 부모와 같은 504 입니다.
 * 연결 후 응답을 기다리다 시간이 초과된 경우는 부모 ExternalApiTimeoutException 을 그대로 씁니다 (과금 가능).
 */
public class ExternalApiConnectException extends ExternalApiTimeoutException {
    public ExternalApiConnectException(String message, Throwable cause) {
        super(message, cause);
    }
}
