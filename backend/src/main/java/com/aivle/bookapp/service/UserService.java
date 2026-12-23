package com.aivle.bookapp.service;

import com.aivle.bookapp.auth.AuthTokenManager;
import com.aivle.bookapp.domain.Book;
import com.aivle.bookapp.domain.User;
import com.aivle.bookapp.exception.*;
import com.aivle.bookapp.repository.BookLikeRepository;
import com.aivle.bookapp.repository.BookRepository;
import com.aivle.bookapp.repository.UserRepository;
import com.aivle.bookapp.utils.image.CoverUtil;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthTokenManager authTokenManager;
    private final EntityManager entityManager;

    private final BookRepository bookRepository;
    private final BookLikeRepository bookLikeRepository;
    private final CoverUtil coverUtil;
    private final CreditService creditService;

    // USER-01. 회원가입 (POST /auth/signup)
    @Transactional
    public void signup(String userId, String password) {

        // 회원 아이디 중복 검증
        validateDuplicateUserId(userId);

        // 비밀번호 해시 처리
        String passwordHash = hashPassword(password);

        // User 객체 생성 및 기본 권한 설정
        User user = new User();
        user.setUserId(userId);
        user.setPasswordHash(passwordHash);
        user.setRole(User.Role.USER);

        // 신규 회원 데이터 저장
        try {
            entityManager.persist(user);
            entityManager.flush();
        } catch (RuntimeException e) {
            if (isDuplicateKeyViolation(e)) {
                throw new DuplicateUserIdException(userId);
            }
            throw e;
        }

        // 가입 크레딧 지급 이력 (잔액은 User 기본값으로 이미 지급됨, 같은 트랜잭션)
        creditService.recordSignup(user);
    }


    // USER-02. 로그인 (POST /auth/login)
    @Transactional // 세션을 저장하므로 쓰기
    public String login(String userId, String password) {

        User user = authenticate(userId, password);

        // 인증 성공 후 세션을 만들고 토큰 발급
        return authTokenManager.issue(user.getUserId());
    }

    // 로그인 회원 및 비밀번호 검증
    public User authenticate(String userId, String password) {

        if (userId == null || userId.isBlank()
                || password == null || password.isBlank()) {
            throw new LoginFailedException();
        }

        User user = userRepository.findByUserId(userId)
                .orElseThrow(LoginFailedException::new);

        if (!verifyPassword(password, user.getPasswordHash())) {
            throw new LoginFailedException();
        }

        return user;
    }

    // USER-03. 현재 로그인한 회원 조회 (GET /auth/me)
    public User getCurrentUser(String authorization) {

        // TODO: JWT 검증 및 사용자 아이디 추출
        // TODO: findAuthenticatedUser(userId) 호출

        throw new UnsupportedOperationException("JWT 인증 구현 예정");
    }

    // 인증된 사용자 아이디 기반 회원 조회
    public User findAuthenticatedUser(String userId) {

        return userRepository.findByUserId(userId)
                .orElseThrow(AuthenticationRequiredException::new);
    }


    // USER-04. 아이디 중복확인 (GET /auth/userIdAvailability)
    public boolean isUserIdAvailable(String userId) {
        return !userRepository.existsByUserId(userId);
    }


    // USER-05. 비밀번호 변경 (PATCH /auth/me/password)
    @Transactional
    public void changePassword(
            String userId,
            String currentPassword,
            String newPassword
    ) {
        User user = findAuthenticatedUser(userId);
        changePassword(user, currentPassword, newPassword);

        // 비밀번호 변경 시 기존 로그인 세션 전체 삭제
        authTokenManager.revokeAll(userId);
    }

    // 회원 비밀번호 변경 로직
    public void changePassword(
            User user,
            String currentPassword,
            String newPassword
    ) {
        // 현재 비밀번호 검증
        if (!verifyPassword(currentPassword, user.getPasswordHash())) {
            throw new PasswordMismatchException();
        }

        // 신규 비밀번호 해시 처리
        String newPasswordHash = hashPassword(newPassword);

        // 회원 비밀번호 변경
        user.setPasswordHash(newPasswordHash);
    }


    // USER-06. 회원 탈퇴 (DELETE /auth/me)
    @Transactional
    public void withdraw(String userId) {
        User user = findAuthenticatedUser(userId);

        withdraw(user);
    }

    // 회원 탈퇴 비즈니스 로직
    @Transactional
    public void withdraw(User user) {
        String userId = user.getUserId();

        // 회원이 남긴 좋아요 전체 삭제
        entityManager.flush();
        bookLikeRepository.deleteByUser_UserId(userId);

        // 회원이 소유한 작품 전체 조회
        List<Book> books = bookRepository.findByOwner_UserId(userId);

        // 삭제할 표지 이미지 경로 추출
                List<String> coverImageUrls = books.stream()
                        .map(Book::getCoverImageUrl)
                        .filter(url -> url != null && !url.isBlank())
                        .distinct()
                        .toList();

        // 회원이 소유한 작품 전체 삭제
                bookRepository.deleteAll(books);
                bookRepository.flush();

        // 로그인 세션 전체 삭제 (login_sessions 가 회원을 FK 로 참조하므로 회원보다 먼저)
                authTokenManager.revokeAll(userId);

        // 회원 데이터 삭제
                userRepository.deleteById(userId);
                userRepository.flush();

        // DB 커밋 성공 후 표지 이미지 및 썸네일 제거
        deleteCoversAfterCommit(coverImageUrls);

        // 탈퇴한 회원의 토큰은 세션이 지워져 인터셉터에서 차단
    }


    // USER-07. 로그아웃 (POST /auth/logout)
    @Transactional
    public void logout(String tokenHash) {

        // 현재 요청에 사용된 로그인 세션 삭제
        authTokenManager.revoke(tokenHash);
    }

    // 공통 비즈니스 로직

    // 회원 아이디 기반 조회
    public User findByUserId(String userId) {
        return userRepository.findByUserId(userId)
                .orElseThrow(() -> new UserNotFoundException(userId));
    }

    // 회원 아이디 중복 검증
    public void validateDuplicateUserId(String userId) {
        if (userRepository.existsByUserId(userId)) {
            throw new DuplicateUserIdException(userId);
        }
    }

    // DB 중복 키 제약 위반 여부 확인
    private boolean isDuplicateKeyViolation(Throwable e) {
        while (e != null) {
            if (e instanceof ConstraintViolationException violation
                    && "23505".equals(violation.getSQLState())) {
                return true;
            }

            e = e.getCause();
        }

        return false;
    }


    // 공통 비밀번호 해시 및 검증

    // 비밀번호 해시 생성
    private String hashPassword(String password) {
        return passwordEncoder.encode(password);
    }

    // 비밀번호 일치 여부 검증
    private boolean verifyPassword(String password, String passwordHash) {
        return passwordEncoder.matches(password, passwordHash);
    }

    // 공통 비즈니스 로직 - DB 커밋 성공 후 표지 파일 일괄 삭제
    private void deleteCoversAfterCommit(List<String> coverImageUrls) {

        if (coverImageUrls.isEmpty()) {
            return;
        }

        TransactionSynchronizationManager.registerSynchronization(
                new TransactionSynchronization() {
                    @Override
                    public void afterCompletion(int status) {
                        if (status == STATUS_COMMITTED) {
                            for (String coverImageUrl : coverImageUrls) {
                                try {
                                    coverUtil.deleteCover(coverImageUrl);
                                } catch (RuntimeException e) {
                                    log.error("표지 파일 삭제 실패: {}",
                                            coverImageUrl, e);
                                }
                            }
                        }
                    }
                }
        );
    }
}