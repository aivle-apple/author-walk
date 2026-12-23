package com.aivle.bookapp.dto;

import com.aivle.bookapp.domain.User;
import lombok.Getter;

// USER-03 내 정보 응답: {"user": {"userId": "...", "role": "user", "credits": 100}}
@Getter
public class MeResponse {

    private final UserInfo user;

    public MeResponse(User user) {
        this.user = new UserInfo(user);
    }

    @Getter
    public static class UserInfo {

        private final String userId;
        private final User.Role role;   // "user"/"admin"으로 직렬화 (@JsonValue)
        private final int credits;      // AI 크레딧 잔액 (관리자는 차감되지 않음)

        public UserInfo(User user) {
            this.userId = user.getUserId();
            this.role = user.getRole();
            this.credits = user.getCredits();
        }
    }
}
