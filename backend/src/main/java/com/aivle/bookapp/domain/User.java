package com.aivle.bookapp.domain;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonValue;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.ColumnDefault;

import java.time.Instant;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "users")
public class User {
    @Id
    @Column(name = "user_id", nullable = false, unique = true, updatable = false, length = 15,
            check = @CheckConstraint(constraint = "regexp_like(user_id, '^[A-Za-z0-9_]{2,15}$')"))
    @NotBlank
    @Pattern(regexp = "[A-Za-z0-9_]{2,15}", message = "아이디는 영문, 숫자, 밑줄로 2~15자여야 합니다.")
    private String userId;

    @Column(nullable = false)
    @NotBlank
    @JsonIgnore
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @NotNull(message = "회원 권한은 필수입니다.")
    @ColumnDefault("'user'")
    @Column(nullable = false, length = 16)
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private Role role = Role.USER;

    public static final int SIGNUP_CREDITS = 100;
    // AI 크레딧 잔액 (가입 시 100, 차감과 환불은 CreditService 의 조건부 UPDATE 로만 변경)
    @ColumnDefault("" + SIGNUP_CREDITS) // data.sql 은 credits 를 넣지 않으므로 H2 에도 기본값 필요
    // updatable = false : 회원 엔티티를 저장할 때 (예: 비밀번호 변경) UPDATE 에서 credits 를 빼서,
    // 그 사이 다른 요청이 차감한 잔액을 읽었던 옛 값으로 되돌리지 않게 함 (JPQL 조건부 UPDATE 에는 영향 없음)
    @Column(nullable = false, updatable = false, check = @CheckConstraint(name = "ck_users_credits", constraint = "credits >= 0"))
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    @Setter(AccessLevel.NONE) // 엔티티로 잔액을 바꾸면 동시 요청에서 덮어쓸 수 있어 setter 를 막음 (조건부 UPDATE로만 바꾸게 함)
    private int credits = SIGNUP_CREDITS;

    @Column(nullable = false, updatable = false)
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private Instant createdAt;

    public enum Role {
        USER("user"), ADMIN("admin");

        @EnumeratedValue
        @JsonValue
        private final String value;

        Role(String value) {
            this.value = value;
        }
    }

    @PrePersist
    private void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}
