# 작가의 산책 : 서버 (backend)

작품 데이터를 저장하고 화면 (frontend) 의 요청에 답하는 Spring Boot 서버입니다.

## 기술 스택

| 구분 | 내용 |
| --- | --- |
| 언어 | Java 17 |
| 프레임워크 | Spring Boot 4.2 (Spring MVC, Spring Data JPA, Validation) |
| DB | H2 (로컬, 메모리) / PostgreSQL (배포, `postgres` 프로필) |
| 기타 | Lombok, DevTools, Gradle |

## 실행하기

**IntelliJ** : `backend` 폴더를 열고 `src/main/java/com/aivle/bookapp/BookappApplication.java` 의 `main` 옆 실행 버튼 (▶) 을 누릅니다. <br>
저장소 루트 (`author-walk`) 를 열었다면 `backend/build.gradle` 을 우클릭해 **Link Gradle Project** 를 먼저 합니다.

**터미널**

```bash
cd backend
./gradlew bootRun       # Windows : gradlew.bat bootRun
```

| 주소 | 내용 |
| --- | --- |
| `http://localhost:8080` | API 서버 |
| `http://localhost:8080/h2-console` | H2 콘솔 (JDBC URL 은 `application.yaml` 의 `spring.datasource.url`) |

화면과 함께 확인하려면 `frontend/.env` 의 `VITE_API_URL` 을 `http://localhost:8080` 으로 바꿉니다.

## 환경 변수

설정하지 않아도 로컬에서는 기본값으로 실행됩니다. <br>
값을 바꾸고 싶을 때만 `backend/.env.example` 을 복사해 `backend/.env` 를 만듭니다.


- Linux 혹은 MacOS
    ```bash
    cd backend
    cp .env.example .env
    ```

- 윈도우
    ```powershell
    cd backend
    Copy-Item .env.example .env
    ```

| 이름 | 기본값 | 설명 |
| --- | --- | --- |
| `PORT` | `8080` | 서버 포트 |
| `APP_CORS_ALLOWED_ORIGINS` | `http://localhost:5173` | CORS 허용 주소, 여러 개면 쉼표로 구분 |
| `COVERS_DIR` | `./covers` | 표지 저장 폴더 (서버를 실행한 폴더 기준) |
| `SPRING_DATASOURCE_URL` | 없음 | PostgreSQL 주소 (`postgres` 프로필에서만 사용) |
| `SPRING_DATASOURCE_USERNAME` | 없음 | PostgreSQL 사용자 |
| `SPRING_DATASOURCE_PASSWORD` | 없음 | PostgreSQL 비밀번호 |
| `SESSION_TTL` | `1h` | 로그인 세션 유효 시간 (예 : `30m`, `1h`), 단위 없이 숫자만 쓰면 초 |
| `OPENAI_API_KEY` | 없음 | 서버 전용 OpenAI 키, 없으면 시작 시 경고 로그만 남기고 AI 기능은 실패 (프론트 `VITE_` 변수에 넣지 않기) |
| `EXTERNAL_API_CONNECT_TIMEOUT` | `5s` | 외부 API 호출 연결 시간 제한, 단위 없이 숫자만 쓰면 밀리초 |
| `EXTERNAL_API_READ_TIMEOUT` | `120s` | 외부 API 응답 대기 시간 제한, 단위 없이 숫자만 쓰면 밀리초. 프론트 표지 생성 대기 (150초), nginx, ALB 보다 짧게 |


- `.env` 는 **서버를 실행한 폴더**에서 읽습니다.   
터미널이면 `backend/`, IntelliJ 는 실행 설정의 Working directory 입니다

- Spring 은 `.env` 를 Java properties 규칙으로 읽습니다.
값에 `"따옴표"`를 붙이지 않고, 경로는 `\` 대신 `/` 로 씁니다
- 사용하지 않는 값은 `# 주석 처리`를 진행합니다.
- Railway 에서는 `.env` 대신 Variables 에 등록합니다.
- PostgreSQL (`postgres` 프로필) 은 Flyway 가 `src/main/resources/db/migration/` 의 SQL 을 순서대로 적용해 테이블을 만들고, `ddl-auto: validate` 가 엔티티와 일치하는지 검사합니다.   
빈 DB 를 연결하면 첫 기동 때 `V1__init.sql` 이 적용됩니다. 엔티티를 바꾸면 `V2__설명.sql` 처럼 새 파일을 추가하고, 이미 적용된 파일은 고치지 않습니다.
- Flyway 이력이 없는 기존 DB (테이블이 이미 있는 DB) 는 그대로 연결하면 기동이 실패합니다. 그 경우 한 번만 `SPRING_FLYWAY_BASELINE_ON_MIGRATE=true` 로 기동해 현재 상태를 V1 로 기록합니다.


## 패키지 구조

```
src/main/java/com/aivle/bookapp/
├── BookappApplication.java    시작점
├── config/                    WebConfig (CORS, 표지 경로, 인터셉터), PasswordConfig,
│                              RestClientConfig (외부 API 호출), OpenAiKeyCheck (키 미설정 경고)
├── auth/                      로그인 토큰 (AuthTokenManager), 비밀번호 해시, 인증 인터셉터, @LoginUser, @LoginToken
│   └── session/               세션 토큰 구현 (SessionTokenManager), 세션 저장소, 세션 설정
├── domain/                    Entity
├── dto/                       요청, 응답 DTO
├── repository/                Repository
├── service/                   Service
├── controller/                Controller
├── exception/                 사용자 정의 예외, GlobalExceptionHandler
└── utils/
    ├── image/                 표지 이미지 검증, 저장, 썸네일 (CoverUtil)
    └── validation/            입력 검증 어노테이션
```

## 엔드포인트

인증이 `필수` 인 요청은 `Authorization: Bearer <토큰>` 헤더가 필요합니다.   
토큰은 `POST /auth/login` 응답의 `token` 입니다.

### 작품

| 메서드 | 주소 | 설명 | 인증 | 응답 |
| --- | --- | --- | --- | --- |
| GET | `/books` | 목록 조회 | 공개 | 200 |
| GET | `/books/mine` | 내 작품 목록 조회 | 필수 | 200 / 401 |
| GET | `/books/{id}` | 상세 조회 | 공개 | 200 / 404 |
| POST | `/books` | 등록 (작성자 = 로그인 회원) | 필수 | 201 / 400 / 401 |
| PATCH | `/books/{id}` | 부분 수정 (작성자 또는 관리자) | 필수 | 200 / 400 / 401 / 403 / 404 |
| DELETE | `/books/{id}` | 삭제 (작성자 또는 관리자) | 필수 | 204 / 401 / 403 / 404 |
| POST | `/books/{id}/likes` | 좋아요 토글, `{"liked": ..., "likes": ...}` 반환 | 필수 | 200 / 401 / 404 |

### 회원

| 메서드 | 주소 | 설명 | 인증 | 응답 |
| --- | --- | --- | --- | --- |
| POST | `/auth/signup` | 회원가입 | 공개 | 201 / 400 / 409 |
| POST | `/auth/login` | 로그인, `{"token": "..."}` 반환 | 공개 | 200 / 401 |
| GET | `/auth/me` | 내 정보 조회 | 필수 | 200 / 401 |
| GET | `/auth/userIdAvailability?userId=` | 아이디 중복 확인 | 공개 | 200 / 400 |
| PATCH | `/auth/me/password` | 비밀번호 변경 | 필수 | 204 / 400 / 401 |
| DELETE | `/auth/me` | 회원 탈퇴 (그 회원의 세션 모두 삭제) | 필수 | 204 / 401 |
| POST | `/auth/logout` | 로그아웃 (이번 기기 세션만 삭제) | 필수 | 204 / 401 |

- 로그인 여부는 Controller 매개변수의 `@LoginUser` 로 확인할 수 있습니다.
  `@LoginUser String userId` 는 로그인이 필수이고 (없으면 401), `@LoginUser(required = false)` 는 로그인하지 않았으면 `null` 을 받습니다.
- 현재 요청의 세션이 필요할 때 (로그아웃) 는 `@LoginToken String tokenHash` 를 씁니다.


## 오류 응답

모든 오류는 같은 JSON 모양으로 응답합니다 (`ApiErrorResponse`).

```json
{
  "message": "화면에 보여 줄 수 있는 설명",
  "errors": { "필드 이름": "그 필드의 오류 메시지" }
}
```

- `errors` 는 특정 입력 필드의 문제일 때만 들어가고, 없으면 응답에서 빠집니다.
- 404 도 `message` 를 담습니다 (예 : `{"message": "작품을 찾을 수 없습니다. id: 1"}`).
- 외부 API 오류 (502, 504) 는 고정 문장만 응답하고, 원인은 서버 로그에 남깁니다.
- 서버 내부 정보 (예외 이름, stack trace) 는 응답에 담지 않고 서버 로그에만 남깁니다.

| 상태 | 언제 | 예시 |
| --- | --- | --- |
| 400 | 요청 본문 검증 실패, JSON 형식 오류, 주소 값 타입 오류 (`/books/abc`), 쿼리 값 검증 실패 | `{"message": "...", "errors": {"title": "작품 제목을 입력해주세요"}}` |
| 400 | 비밀번호 변경 시 현재 비밀번호 불일치 | `{"message": "현재 비밀번호가 일치하지 않습니다.", "errors": {"currentPassword": "..."}}` |
| 401 | 로그인이 필요한 요청에 토큰이 없거나 유효하지 않음, 탈퇴한 회원의 토큰 | `{"message": "로그인이 필요합니다."}` + `WWW-Authenticate: Bearer` 헤더 |
| 401 | 로그인 실패 (아이디가 없거나 비밀번호가 틀림, 둘을 구분하지 않음) | `{"message": "아이디 또는 비밀번호가 맞지 않습니다."}` |
| 403 | 로그인은 했지만 작성자도 관리자도 아님 | `{"message": "권한이 없습니다."}` |
| 404 | 작품이 없음, 없는 주소 | `{}` (빈 객체) |
| 409 | 이미 사용 중인 아이디로 가입 | `{"message": "...", "errors": {"userId": "이미 사용 중인 아이디입니다."}}` |
| 500 | 처리하지 못한 서버 오류 | `{"message": "서버 오류가 발생했습니다."}` |
