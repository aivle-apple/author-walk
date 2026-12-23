package com.aivle.bookapp.exception;

/**
 * 외부 API 가 오류 상태 (4xx, 5xx) 로 응답해 요청을 처리하지 않았을 때 던지는 예외
 *
 * 예) OpenAI 키 오류 401, 사용량 한도 429, 서버 오류 5xx
 * 요청이 처리되지 않았으므로 외부 API 과금이 없습니다. 응답은 부모와 같은 502 입니다.
 */
public class ExternalApiRejectedException extends ExternalApiErrorException {
    public ExternalApiRejectedException(String message) {
        super(message);
    }
}
