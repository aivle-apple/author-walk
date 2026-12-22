package com.aivle.bookapp;

import com.aivle.bookapp.auth.AuthTokenManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.concurrent.ThreadLocalRandom;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 로그인부터 보호 API 까지 실제 요청으로 확인합니다. (인터셉터, 세션 테이블, 트랜잭션까지 한 번에)
 * <p>
 * 클래스에 {@code @Transactional} 을 붙이지 않습니다.
 * 테스트 트랜잭션이 감싸면 login 의 트랜잭션 설정 (readOnly 여부) 이 가려져, 세션이 저장되지 않는 문제를 잡지 못합니다.
 */
@SpringBootTest
@AutoConfigureMockMvc
class AuthSessionFlowTests {

    private static final String PASSWORD = "Password123!";

    @Autowired MockMvc mockMvc;
    @Autowired AuthTokenManager authTokenManager;

    @Test
    void 로그인한_토큰으로_보호_API_를_쓰고_세션을_끊으면_401() throws Exception {
        String userId = "flow" + ThreadLocalRandom.current().nextInt(1_000_000); // 트랜잭션 롤백이 없어 매번 새 아이디
        String body = "{\"userId\":\"" + userId + "\",\"password\":\"" + PASSWORD + "\"}";

        mockMvc.perform(post("/auth/signup").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated());

        String response = mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String token = response.replaceAll(".*\"token\":\"([^\"]+)\".*", "$1");

        // 로그인한 토큰 -> 200, 틀린 토큰 -> 401
        mockMvc.perform(get("/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.credits").value(100)); // 가입 크레딧
        mockMvc.perform(get("/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer x" + token))
                .andExpect(status().isUnauthorized());

        // 그 회원 세션을 모두 끊으면 (비밀번호 변경, 탈퇴) 같은 토큰도 401
        authTokenManager.revokeAll(userId);
        mockMvc.perform(get("/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }
}
