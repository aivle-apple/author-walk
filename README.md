# 작가의 산책 (Author Walk)

> 집필의 진입장벽을 낮추고 콘텐츠 공급과 독자 참여를 확대하는 AI 창작 플랫폼

`KT AIVLE School 10기` · `02반 04조` · `5차 미니프로젝트` · `도서관리시스템 및 AI 표지 이미지 생성`

6차 CI 설정은 [CodePipeline 연결 가이드](docs/codepipeline-guide.md)를 참고합니다.   
CodeBuild는 **Java 17과 Node.js 24를 지원하는 이미지**를 선택하고, 결과물은 최상위 `dist/`에 모읍니다.

## 1. 프로젝트 개요

### 1.1 서비스 소개

작가의 산책은 예비 작가와 아마추어 창작자가 전문 디자인 역량 없이도 작품을 등록하고 AI로 표지를 제작할 수 있는 도서관리 서비스입니다. 독자는 다양한 작품을 탐색하고 본문을 읽으며 좋아요로 관심을 표현할 수 있습니다.

4차 미니프로젝트에서 구축한 React + json-server 기반 서비스의 화면과 API 데이터 계약을 유지하면서, 5차 미니프로젝트에서는 Spring Boot, JPA, 관계형 데이터베이스 기반의 백엔드로 전환했습니다. 작품 CRUD, 회원 인증·인가, 입력 검증, 예외 처리, AI 표지 생성 및 저장까지 연결하여 풀스택 서비스로 구현했습니다.

### 1.2 기획 배경 및 목표

| 구분 | 내용 |
| --- | --- |
| 문제 정의 | 초기 창작자는 작품 게재와 표지 디자인에 부담을 느끼고, 독자는 새로운 작품을 발견할 접점이 제한적임 |
| 목표 사용자 | 예비 작가, 아마추어 창작자, 독립 출판에 관심 있는 사용자 및 온라인 문학 독자 |
| 벤치마킹 | 브런치스토리 등 온라인 창작·콘텐츠 플랫폼의 작품 게재 및 독자 참여 방식 |
| 핵심 가치 | 집필 진입장벽 완화, AI 기반 표지 제작, 콘텐츠 공급 확대, 독자 참여 증진 |
| 시장 진입 방향 | 쉽게 작품을 등록하고 읽을 수 있는 핵심 기능으로 초기 창작자와 독자를 확보 |

### 1.3 서비스 흐름

```mermaid
flowchart LR
    A[회원가입 / 로그인] --> B[작품 작성 및 등록]
    B --> C[작품 수정 화면]
    C --> D[AI 작품 분석 및 표지 생성]
    D --> E[표지 미리보기 및 저장]
    E --> F[작품 목록 및 상세 열람]
    G[독자] --> F
    F --> H[좋아요]
    A --> I[마이페이지 / 내 작품]
```

### 1.4 시스템 아키텍처

```mermaid
flowchart LR
    U[사용자 브라우저] --> F[React / Vite]
    F <-->|REST API / JSON / Bearer Token| B[Spring Boot]
    B --> C[Controller]
    C --> S[Service]
    S --> AI[OpenAIClient]
    AI <-->|Responses API / Images API| O[OpenAI API]
    S --> R[Repository / JPA]
    R --> DB[(H2 / PostgreSQL)]
    S --> V[표지 이미지 파일 저장소]
    B --> V
```

- 로컬: React + Spring Boot + H2 인메모리 DB
- 배포 구성: Vercel 프론트엔드 + Railway 백엔드·PostgreSQL + 이미지 영구 저장용 Volume
- AI 연동: React는 서비스 로그인 토큰으로 Spring Boot의 BOOK-07·08을 호출합니다. Spring Boot의 `OpenAIClient`는 서버 환경변수 `OPENAI_API_KEY`로 OpenAI API를 호출하고, 분석 결과 또는 표지 미리보기 데이터를 반환합니다. 표지 저장은 BOOK-04에서 처리합니다.

## 2. 기술 스택

| 영역 | 기술 | 활용 목적 |
| --- | --- | --- |
| Frontend | React 19, JavaScript, Vite 8, React Router 7, CSS | SPA 화면, 라우팅, 사용자 상태 및 API 연동 |
| Backend | Java 17, Spring Boot 4.2.0, Spring MVC | REST API 및 비즈니스 로직 |
| ORM / Validation | Spring Data JPA, Hibernate, Jakarta Validation | DB 연동, 데이터 검증 및 트랜잭션 |
| Database | H2, PostgreSQL | 로컬 개발 및 배포 데이터 저장 |
| Authentication | Bearer Token, DB Session, SHA-256, Argon2 | 로그인 세션 및 비밀번호 보호 |
| AI | OpenAI Responses API (`gpt-4.1-mini`), Images API (`gpt-image-2`) | 작품 분석, 장르·소개·요약 생성, 표지 생성 |
| Image | Java ImageIO, webp-imageio | 이미지 검증, PNG 원본 및 WebP 썸네일 저장 |
| Build / Test | Gradle, npm, ESLint, JUnit Platform, Postman | 빌드, 코드 검사, API 검증 |
| Collaboration | Git, GitHub | 브랜치 관리 및 협업 |
| Deployment | Railway, Vercel | 백엔드·DB·프론트엔드 배포 |

## 3. 실행 방법

### 3.1 사전 준비

- Git, JDK 17, Node.js 24.7 이상 및 npm
- AI 기능을 실행하려면 백엔드 실행 환경에 `OPENAI_API_KEY`를 설정합니다.
- PostgreSQL은 배포 프로필에서 사용하며 로컬 실행에는 별도 DB 설치가 필요하지 않습니다.

> 문서의 저장소명, 로컬 주소·포트, 배포 도메인, 계정 및 파일 경로 예시는 설명용입니다. 실제 환경에 맞게 변경하세요. API 엔드포인트 및 프로젝트 내부 경로는 코드 기준으로 작성했습니다.

```bash
git clone --branch dev https://github.com/example-owner/example-repository.git
cd example-repository
```

### 3.2 백엔드 실행

첫 번째 터미널에서 실행합니다.

로컬에서 AI 기능을 확인할 때는 `backend/.env`에 `OPENAI_API_KEY`를 설정한 뒤 `backend` 디렉터리에서 서버를 실행합니다. 이미지 생성 시간이 길어지는 환경에서는 3.4절의 응답 제한 설정을 사용합니다.

```bash
cd backend
./gradlew bootRun
```

Windows PowerShell:

```powershell
cd backend
.\gradlew.bat bootRun
```

IntelliJ IDEA에서는 `backend/build.gradle`을 Gradle 프로젝트로 연결하고 `BookappApplication.java`를 실행해도 됩니다.

| 설정 | 예시 |
| --- | --- |
| API 주소 | `http://localhost:8080` |
| H2 콘솔 | `http://localhost:8080/h2-console` |
| H2 JDBC URL | `jdbc:h2:mem:bookapp` |
| 로그인 정보 | `application.yaml`의 로컬 프로필 참조 |

기본 로컬 프로필에서는 H2 및 `data.sql` 초기 데이터를 사용합니다. H2 인메모리 DB의 데이터는 서버 종료 시 유지되지 않습니다.

### 3.3 프론트엔드 실행

두 번째 터미널을 열고 아래 명령을 실행합니다.

```bash
cd frontend
npm ci
cp .env.example .env
```

Windows에서는 `Copy-Item .env.example .env`를 사용합니다. 기존 `.env`가 있다면 덮어쓰지 않고 API 주소만 변경합니다.

`frontend/.env`:

```dotenv
VITE_API_URL=/api
```

`/api`로 시작하는 요청은 Vite 개발 서버가 `/api`를 떼고 `http://localhost:8080`으로 전달합니다. 배포 환경에서 Nginx가 하는 처리와 같습니다. `.env`가 없어도 기본값 `/api`를 사용합니다.

```bash
npm run dev
```

브라우저에서 `http://localhost:5173` (예시)에 접속합니다. 최종 Spring Boot 연동 환경에서는 기존 `npm run server`(json-server)를 함께 실행할 필요가 없습니다.

### 3.4 환경변수

| 위치 | 변수 | 예시 / 설명 |
| --- | --- | --- |
| Frontend | `VITE_API_URL` | `/api` : API 기준 주소, 경로만 또는 전체 주소 (`https://.../`) 가능 |
| Backend | `PORT` | `8080` — 서버 포트 |
| Backend | `APP_CORS_ALLOWED_ORIGINS` | `http://localhost:5173` — 쉼표로 여러 Origin 설정 |
| Backend | `COVERS_DIR` | `./covers` — 표지 저장 위치 |
| Backend | `SESSION_TTL` | `1h` — 로그인 세션 유효 시간 |
| Backend | `SPRING_PROFILES_ACTIVE` | `postgres` — 배포 DB 프로필 |
| Backend | `SPRING_DATASOURCE_URL` | `jdbc:postgresql://example-db:5432/example_db` |
| Backend | `SPRING_DATASOURCE_USERNAME` | `example_user` |
| Backend | `SPRING_DATASOURCE_PASSWORD` | 실제 비밀번호는 환경변수로 별도 설정 |
| Backend | `OPENAI_API_KEY` | AI 분석·표지 생성에 필요한 서버 전용 키. 키를 비워 두면 시작 시 경고를 남기고 서버는 정상 기동 |
| Backend | `EXTERNAL_API_CONNECT_TIMEOUT` | 기본 `5s` — 외부 API 연결 제한 |
| Backend | `EXTERNAL_API_READ_TIMEOUT` | 기본 `25s` — 외부 API 응답 제한. 표지 생성 검증 시 설정 예시 `120s` |

백엔드 `.env`는 실행 디렉터리 기준으로 읽습니다. 로컬에서는 `backend/.env`, 배포에서는 Railway 백엔드 서비스에 `OPENAI_API_KEY`를 설정합니다. 사용자는 서비스 로그인으로 AI 기능을 이용합니다. `.env`, DB 비밀번호, 토큰, OpenAI API 키는 Git에 커밋하지 않으며 `VITE_` 환경변수에는 공개 가능한 값만 설정합니다.

### 3.5 배포 구성 (Railway / Vercel)

```mermaid
flowchart LR
    G[GitHub dev] --> F[Vercel / frontend]
    G --> B[Railway / backend]
    U[사용자 브라우저] --> F
    U <-->|HTTPS / CORS| B
    B <-->|작품 분석 / 표지 생성| O[OpenAI API]
    B <-->|JDBC / 내부 네트워크| P[(PostgreSQL)]
    B --> V[Volume /data/covers]
```

| 항목 | 설정 예시 |
| --- | --- |
| Railway Root Directory | `/backend` |
| Railway Java | 17 (`RAILPACK_JDK_VERSION=17`) |
| Railway DB 프로필 | `SPRING_PROFILES_ACTIVE=postgres` |
| Railway 표지 Volume | `/data` 마운트, `COVERS_DIR=/data/covers` |
| Railway 공개 API | `https://example-backend.up.railway.app` |
| Vercel Root Directory | `frontend` |
| Vercel Build / Output | `npm run build` / `dist` |
| Vercel 공개 주소 | `https://example-frontend.vercel.app` |
| Vercel 환경변수 | `VITE_API_URL=https://example-backend.up.railway.app` |
| Railway CORS | `APP_CORS_ALLOWED_ORIGINS=https://example-frontend.vercel.app` |
| Railway AI 설정 | `OPENAI_API_KEY`, 필요 시 `EXTERNAL_API_READ_TIMEOUT=120s` |

배포 순서: GitHub 브랜치 준비 → Railway PostgreSQL 생성 → Spring Boot 환경변수 및 Volume 설정 → 백엔드 배포 → Vercel 프론트엔드 배포 → CORS 주소 설정 및 재배포 → 통합 검증.

Railway 시작 명령 예시:

```bash
sh -c 'java $JAVA_OPTS -Dserver.port=$PORT -jar $(ls -1 build/libs/*.jar | grep -v plain | head -1)'
```

PostgreSQL 프로필은 기본적으로 `ddl-auto: validate`를 사용합니다. 완전히 비어 있는 파일럿 DB는 스키마 생성 절차를 거쳐 준비하고, 기존 DB는 변경사항을 검토한 마이그레이션을 적용합니다. DB와 이미지 Volume을 유지하면 일반적인 재배포에서 데이터가 보존됩니다. 상세 설정은 [배포 가이드](docs/deployment-guide.md)를 참고합니다.

## 4. API 명세

기본 URL 예시: `http://localhost:8080` · 데이터 형식: JSON / UTF-8 / camelCase

인증이 필요한 API에는 `Authorization: Bearer <token>`을 전달합니다. 등록·수정 권한과 소유자는 서버가 확인합니다.

### 4.1 작품 API

| ID | Method | Endpoint | 기능 | 권한 | 성공 응답 |
| --- | --- | --- | --- | --- | --- |
| BOOK-01 | GET | `/books` | 전체 작품 조회 | 공개 | 200 `BookResponse[]` |
| BOOK-02 | GET | `/books/{id}` | 상세 조회 | 공개 | 200 `BookResponse` |
| BOOK-03 | POST | `/books` | 작품 등록 | 로그인 | 201 `BookResponse` |
| BOOK-04 | PATCH | `/books/{id}` | 작품 부분 수정 및 표지 저장·삭제 | 소유자 / 관리자 | 200 `BookResponse` |
| BOOK-05 | DELETE | `/books/{id}` | 작품 삭제 | 소유자 / 관리자 | 204 |
| BOOK-06 | GET | `/books/mine` | 내 작품 조회 | 로그인 | 200 `BookResponse[]` |
| LIKE | POST | `/books/{id}/likes` | 좋아요 등록·취소 | 로그인 | 200 `{liked, likes}` |

### 4.2 AI 연동 API

React의 AI 화면은 아래 Spring Boot API에 서비스 로그인 토큰을 전달합니다. Spring Boot는 BOOK-07에서 OpenAI Responses API를, BOOK-08에서 OpenAI Images API를 호출합니다.

| 기능 ID | Method | Endpoint | 요청 | 권한 | 성공 응답 |
| --- | --- | --- | --- | --- | --- |
| BOOK-07 | POST | `/books/summary` | `title`, `content` (본문 최대 100,000자) | 로그인 | 200 `{genre, introduction, summary, warnings}` |
| BOOK-08 | POST | `/books/cover/generate` | `title`, `author`, `genre`, `summary`, 선택값 `quality` (기본 `medium`) | 관리자 | 200 `{coverImageDataUrl}` (PNG Data URL) |
| BOOK-04 | PATCH | `/books/{id}` | `coverImageUrl` (선택한 미리보기의 Data URL) | 작품 소유자 또는 관리자 | 200 `BookResponse` |

BOOK-07·08은 작품 ID 없이 현재 수정 폼의 값으로 호출할 수 있습니다. 본문 기반 표지 생성은 BOOK-07의 분석 결과에서 장르와 요약을 받아 BOOK-08에 전달합니다. 사용자가 편집한 장르·요약으로도 BOOK-08을 호출할 수 있습니다.

### 4.3 회원·인증 API

| ID | Method | Endpoint | 기능 | 권한 | 성공 응답 |
| --- | --- | --- | --- | --- | --- |
| USER-01 | POST | `/auth/signup` | 회원가입 | 공개 | 201 `{message}` |
| USER-02 | POST | `/auth/login` | 로그인 및 세션 토큰 발급 | 공개 | 200 `{token}` |
| USER-03 | GET | `/auth/me` | 내 회원 정보 | 로그인 | 200 `MeResponse` |
| USER-04 | GET | `/auth/userIdAvailability?userId=example_user` | 아이디 중복 확인 | 공개 | 200 `{available}` |
| USER-05 | PATCH | `/auth/me/password` | 비밀번호 변경 | 로그인 | 204 |
| USER-06 | DELETE | `/auth/me` | 회원 탈퇴 | 로그인 | 204 |
| USER-07 | POST | `/auth/logout` | 로그아웃 | 로그인 | 204 |

### 4.4 요청·응답 예시

**작품 등록 (POST `/books`)**

```json
{
  "title": "새벽의 등대",
  "author": "홍길동",
  "description": "외딴섬 등대지기의 이야기",
  "content": "안개가 짙은 새벽, 등대의 불빛이 켜졌다."
}
```

**공통 작품 응답 (BookResponse)**

```json
{
  "id": 1,
  "title": "새벽의 등대",
  "author": "홍길동",
  "description": "외딴섬 등대지기의 이야기",
  "content": "안개가 짙은 새벽, 등대의 불빛이 켜졌다.",
  "userId": "example_user",
  "coverImageUrl": null,
  "coverThumbnailUrl": null,
  "createdAt": "2026-12-01T00:00:00Z",
  "updatedAt": "2026-12-01T00:00:00Z",
  "likes": 0,
  "liked": false
}
```

**작품 부분 수정 (PATCH `/books/1`)**

```json
{"title":"새벽의 등대 (개정)"}
```

**AI 표지 저장 (PATCH `/books/1`)**

```json
{"coverImageUrl":"data:image/png;base64,..."}
```

`...`는 실제 이미지 데이터의 자리 표시자입니다. 표지 삭제는 `{"coverImageUrl":null}`을 전달합니다. 전달하지 않은 필드는 기존 값을 유지합니다.

### 4.5 HTTP 상태 및 공통 예외

| 상태 | 처리 내용 |
| --- | --- |
| 200 / 201 / 204 | 조회·수정 성공 / 등록 성공 / 본문 없는 성공 |
| 400 | 입력 검증 실패, 잘못된 JSON, 경로 매개변수 타입 오류 |
| 401 | 인증 실패, 누락·만료·무효화된 토큰 |
| 403 | 작품 수정·삭제 권한 없음 또는 관리자 전용 표지 생성 권한 없음 |
| 404 | 작품·회원 또는 요청 경로 없음 (`message` 반환) |
| 409 | 중복 아이디 및 데이터 제약 위반 |
| 500 | 처리되지 않은 서버 오류 |
| 502 | OpenAI 오류 응답 또는 분석·이미지 응답 검증 실패 |
| 504 | OpenAI 연결 실패 또는 응답 시간 초과 |

```json
{
  "message": "입력값을 확인해 주세요.",
  "errors": {"title": "제목을 확인해 주세요."}
}
```

세부 데이터 계약은 [API 정의서](docs/Book_API_Spec.md)를 참고합니다. BOOK-07·08의 구현 상태와 권한은 PR #73이 병합된 `dev`를 기준으로 위 표에 정리했습니다.

## 5. R&R (역할 및 업무 분담)

| 팀원 | 주담당 역할 | 주요 업무 |
| --- | --- | --- |
| 박우준 | PM · 기획 | ERD / API 정의서, README 작성, 발표 자료 준비, 통합 이슈 추적 |
| 박주훈 | 통합 · 예외 처리 | WebConfig(CORS), GlobalExceptionHandler, 풀스택 디버깅, 인증 및 인가 |
| 권유라 | 백엔드 개발 (3) | BookController, 5종 CRUD 엔드포인트, 입력 검증, Postman 테스트 |
| 이정준 | AI · Frontend 연동 | React 코드 분석, fetch URL 변경 및 1차 연동, OpenAI 표지 흐름, E2E 시연 준비 |
| 김가영 | 백엔드 개발 (2) | BookService, 비즈니스 로직, BookNotFoundException, @Transactional |
| 이시화 | 백엔드 개발 (1) | Book Entity, BookRepository, H2 콘솔 확인, Lombok 적용 |

역할은 전담이 아닌 주담당 기준으로 분배했으며, 기능 구현과 통합 과정에서 상호 협업했습니다.

## 6. 트러블슈팅

### 6.1 JWT 인증 방식에서 DB 세션 방식으로 전환

| 단계 | 내용 |
| --- | --- |
| 문제 | 기존 JWT는 로그아웃하거나 비밀번호를 변경해도 만료 전 토큰을 즉시 무효화하기 어려움 |
| 원인 | 서버가 토큰 상태를 저장하지 않고 서명·만료를 검증하며, 초 단위 발급 시각으로 같은 초에 발급된 토큰을 구분하기 어려움 |
| 해결 | SecureRandom으로 생성한 불투명 토큰을 발급하고 SHA-256 해시만 `login_sessions`에 저장. 요청 시 세션과 만료 여부 검증 |
| 결과 | 로그아웃은 현재 세션만 삭제하고, 비밀번호 변경·회원 탈퇴는 전체 세션을 삭제하여 즉시 무효화. 기존 Bearer 인증 계약 유지 |

### 6.2 프론트엔드·백엔드 API 연동 및 CORS

| 단계 | 내용 |
| --- | --- |
| 문제 | 기존 json-server 주소 또는 다른 Origin을 호출하면 작품 조회·회원가입 등 API 통신 실패 |
| 원인 | Vite의 API 주소와 Spring Boot의 CORS 허용 Origin 및 포트가 일치하지 않음 |
| 해결 | `VITE_API_URL`로 서버 주소 통합, `APP_CORS_ALLOWED_ORIGINS`를 통해 허용 Origin 외부화, OPTIONS 및 Authorization 헤더 허용 |
| 결과 | 로컬과 배포 환경을 환경변수로 분리하고 소스코드 변경 없이 통신 설정 가능 |

### 6.3 PATCH 표지 저장 시 기존 작품 정보 보존

| 단계 | 내용 |
| --- | --- |
| 문제 | 표지만 수정할 때 생략된 소개나 본문이 기본값 또는 null로 덮어써질 수 있음 |
| 원인 | 요청 필드 미전송과 명시적 null을 구분하지 않는 DTO 구조 |
| 해결 | `BookUpdateRequest`의 `@JsonSetter`와 필드별 provided 플래그로 전달 여부 추적. 명시적 null 검증 및 전달된 필드만 수정 |
| 결과 | 표지 단독 저장·삭제와 일반 부분 수정에서 다른 작품 데이터 보존 |

### 6.4 DB와 이미지 파일 간 정합성

| 단계 | 내용 |
| --- | --- |
| 문제 | DB 저장 실패 시 신규 표지 파일이 남거나, 수정 실패에도 기존 파일이 삭제될 수 있음 |
| 해결 | `@Transactional` 및 `TransactionSynchronizationManager`로 롤백 시 신규 파일 삭제, 커밋 성공 후 기존 파일 삭제 |
| 결과 | DB 변경 결과에 맞춰 파일을 정리하고 원본·썸네일 경로와 실제 파일의 불일치 위험 감소 |

### 6.5 HTTP 응답과 배포 데이터 관리

- **204 응답 파싱:** 삭제·로그아웃 등 본문이 없는 응답에서 JSON 파싱 오류가 발생하지 않도록 공통 API 모듈에서 `204`를 별도로 처리했습니다.
- **404 경로 구분:** API 경로는 `/books`이며 `/api/books` 또는 `/`를 정상 API로 가정하지 않습니다. SPA 직접 접근·새로고침은 `vercel.json`의 rewrite 설정으로 처리합니다.
- **데이터 유지:** 로컬 H2와 PostgreSQL 배포 프로필을 분리하고, 배포 구성에서 DB Volume 및 표지용 Volume을 구분합니다.

> 인증 전환은 조별 발표자료의 트러블슈팅 내용이며, 나머지는 코드와 배포 가이드에 근거한 연동·구현 이슈 및 대응입니다.

### 6.6 AI 표지 생성 타임아웃

- BOOK-08 요청의 프론트엔드 대기 한도는 150초입니다. Spring Boot의 OpenAI 응답 제한은 기본 25초이므로 이미지 생성이 길어지면 서버가 먼저 `504`를 반환할 수 있습니다. 로컬 `backend/.env`와 Railway에서는 필요에 따라 `EXTERNAL_API_READ_TIMEOUT=120s`처럼 응답 제한을 조정할 수 있습니다.
- 화면은 서버 `504`와 브라우저 `TimeoutError`에 대해 재시도 안내를 표시합니다. 백엔드에는 외부 API 타임아웃 전달과 `504` 응답을 검증하는 테스트가 포함되어 있습니다.
- PR #73에는 백엔드 테스트 172개 통과가 기록되어 있습니다(프론트엔드 PR #72 병합 전 통합 기준). 실제 OpenAI 키를 사용한 화면 검증은 PR의 확인 항목에 남아 있습니다. 통합 검증에서는 작품 분석, 두 표지 생성 흐름, 미리보기 후 저장, 일반 회원의 `403`, 타임아웃 시 기존 표지 유지를 확인합니다. [PR #73](https://github.com/J4BEZ/author-walk/pull/73)

## 7. 주요 구현 결과 (미션 1~7)

| 미션 | 구현 결과 |
| --- | --- |
| 1 | ERD 및 API 정의, Book Entity / Repository 설계 |
| 2 | Controller–Service–Repository 계층 골격, Spring Boot 기본 설정 및 CORS |
| 3 | 전체·상세 조회 API, 응답 DTO, Postman 검증 시나리오 |
| 4 | 등록·부분 수정·삭제 API, 입력 검증, React 연동 |
| 5 | 사용자 정의 예외 및 서비스 트랜잭션 |
| 6 | GlobalExceptionHandler 기반 404 / 400 및 공통 오류 처리 |
| 7 | Spring Boot를 통한 AI 작품 분석·표지 생성, React 미리보기, PATCH 표지 저장 |

### 7.1 미션 1·2 — 설계 및 계층 골격

#### ERD

회원·작품·좋아요·로그인 세션을 4개 테이블로 구성했습니다.

```mermaid
erDiagram
    USERS ||--o{ BOOKS : owns
    USERS ||--o{ BOOK_LIKES : registers
    BOOKS ||--o{ BOOK_LIKES : receives
    USERS ||--o{ LOGIN_SESSIONS : holds
    USERS {
        VARCHAR user_id PK
        VARCHAR password_hash
        VARCHAR role
        TIMESTAMP created_at
    }
    BOOKS {
        BIGINT id PK
        VARCHAR title
        VARCHAR author
        TEXT description
        TEXT content
        VARCHAR user_id FK
        VARCHAR cover_image_url
        VARCHAR cover_thumbnail_url
        TIMESTAMP created_at
        TIMESTAMP updated_at
    }
    BOOK_LIKES {
        BIGINT id PK
        BIGINT book_id FK
        VARCHAR user_id FK
    }
    LOGIN_SESSIONS {
        VARCHAR token_hash PK
        VARCHAR user_id FK
        TIMESTAMP expires_at
    }
```

- `BOOKS.user_id`: 인증된 회원을 작품 소유자로 연결
- `BOOK_LIKES`: `(book_id, user_id)` 유일성 제약 및 작품 삭제 연쇄 처리
- `LOGIN_SESSIONS`: 토큰 해시·회원 FK·만료 시각 저장
- `BOOKS`: 원본과 썸네일 경로, 생성·수정 시각 관리

상세 설계는 [ERD 설계서](docs/Book_ERD.md) 및 [API 정의서](docs/Book_API_Spec.md)를 참고합니다.

#### 계층별 구조

```mermaid
flowchart TD
    A[React API Client] --> C[BookController / UserController]
    C --> S[BookService / UserService / BookLikeService]
    S --> R[Spring Data JPA Repository]
    R --> D[(H2 / PostgreSQL)]
    S --> F[CoverUtil]
    F --> I[표지 파일]
    C -.-> E[GlobalExceptionHandler]
    W[WebConfig / AuthInterceptor] --> C
```

| 계층 | 구현 내용 |
| --- | --- |
| Domain | Book, User, BookLike, LoginSession 엔티티 및 관계 매핑 |
| Repository | JpaRepository 기반 조회 및 영속성 처리 |
| Service | CRUD, 소유자 검증, 좋아요, 회원·세션 및 트랜잭션 |
| Controller | REST 요청 매핑, 입력 검증, 응답 상태 처리 |
| DTO | BookResponse, BookUpdateRequest 등 요청·응답 데이터 계약 |
| Config / Auth | CORS, 표지 정적 리소스, 토큰 인증 및 인가 |
| Exception | 사용자 정의 예외 및 전역 오류 응답 |

**Book.java 핵심 발췌**

```java
@Entity
@Table(name = "books", indexes = @Index(name = "idx_books_user_id", columnList = "user_id"))
@DynamicUpdate
@Getter
@Setter
@NoArgsConstructor
public class Book {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private Long id;

    @Column(nullable = false, length = 400)
    @SafeTitle
    private String title;
    // 나머지 필드 생략
}
```

**BookRepository.java 핵심 발췌**

```java
public interface BookRepository extends JpaRepository<Book, Long> {
    List<Book> findByTitle(String title);
    List<Book> findByTitleContaining(String keyword);
    List<Book> findByTitleAndAuthor(String title, String author);
    List<Book> findByAuthor(String author);
    List<Book> findByOwner_UserId(String userId);
}
```

**WebConfig.java — CORS 핵심 발췌**

```java
@Override
public void addCorsMappings(CorsRegistry registry) {
    registry.addMapping("/**")
            .allowedOriginPatterns(allowedOrigins)
            .allowedMethods("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS", "HEAD")
            .allowedHeaders("*")
            .maxAge(3600);
}
```

허용 Origin은 `application.yaml`의 `APP_CORS_ALLOWED_ORIGINS` 설정으로 관리합니다.

### 7.2 미션 3·4 — CRUD, 입력 검증 및 프론트엔드 연동

**BookController.java — 조회 2종**

```java
@GetMapping
public List<BookResponse> getBooks(@LoginUser(required = false) String userId) {
    return bookService.findAllResponse(userId);
}

@GetMapping("/{id}")
public BookResponse getBook(@LoginUser(required = false) String userId,
                            @PathVariable Long id) {
    return bookService.findByIdResponse(id, userId);
}
```

**BookController.java — 등록·수정·삭제**

```java
@PostMapping
public ResponseEntity<BookResponse> createBook(@LoginUser String userId,
                                               @Valid @RequestBody Book book) {
    BookResponse saved = bookService.createResponse(book, userId);
    return ResponseEntity.status(HttpStatus.CREATED).body(saved);
}

@PatchMapping("/{id}")
public BookResponse updateBook(@LoginUser String userId,
                               @PathVariable Long id,
                               @Valid @RequestBody BookUpdateRequest request) {
    return bookService.updateResponse(id, request, userId);
}

@DeleteMapping("/{id}")
public ResponseEntity<Void> deleteBook(@LoginUser String userId,
                                       @PathVariable Long id) {
    bookService.delete(id, userId);
    return ResponseEntity.noContent().build();
}
```

입력 검증은 `@Valid`, `@NotNull`, `@Pattern` 및 사용자 정의 검증(`@SafeTitle`, `@NotVisuallyBlank`, `@NoInvisibleChars`, `@NoZalgo`)을 사용합니다. 최종 코드에서는 일반 공백 검사보다 화면상 공백 및 유니코드 입력까지 고려했습니다.

| 필드 | 검증 기준 |
| --- | --- |
| 제목 | 한 줄, 1~100자, 화면상 공백 및 비가시 문자 제한 |
| 작가명 | 2~15자, 공백만 입력 불가 |
| 작품 소개 | 0~500자, 줄바꿈 허용 |
| 본문 | 필수, 화면상 공백만으로 구성 불가 |
| PATCH | 미전송 필드 보존, 일반 텍스트 필드의 명시적 null 검증 |

**React API 연동 — `booksApi.js` 발췌**

```javascript
export async function updateBook(id, changes, token) {
  return apiRequest(`/books/${id}`, {
    method: 'PATCH',
    token,
    expectedStatus: 200,
    body: changes,
  });
}

export async function deleteBook(id, token) {
  await apiRequest(`/books/${id}`, { method: 'DELETE', token, expectedStatus: 204 });
}
```

공통 `client.js`가 `VITE_API_URL`과 요청 경로를 연결하고, 인증 헤더·JSON·204 응답을 처리합니다. `useBookList`는 서버 응답을 기준으로 등록 시 배열 추가, 수정 시 `map`, 삭제 시 `filter`를 적용하여 화면 상태를 갱신합니다.

#### Postman 및 프론트 연동 검증 기준

Postman에서 Base URL을 예시 `http://localhost:8080`으로 설정하고, 로그인 응답 토큰을 보호 API의 Bearer Token에 지정합니다.

| 테스트 | 요청 | 기대 결과 |
| --- | --- | --- |
| 목록 조회 | GET `/books` | 200, 배열 |
| 상세 조회 | GET `/books/1` | 200, 해당 작품 |
| 등록 | POST `/books` | 201, 신규 ID 및 소유자 |
| 수정 | PATCH `/books/1` | 200, 전달 필드 변경 |
| 삭제 | DELETE `/books/1` | 204, 응답 본문 없음 |
| 존재하지 않는 작품 | GET `/books/999999` | 404, `{"message":"작품을 찾을 수 없습니다. id: 999999"}` |
| 잘못된 ID | GET `/books/abc` | 400 |
| 필수 입력 누락 | POST `/books` | 400, 오류 정보 |
| 인증 없이 등록 | POST `/books` | 401 |
| 타인 작품 수정 | PATCH `/books/1` | 403 (관리자 제외) |

실제 UI 검증 흐름: 회원가입 → 로그인 → 전체 작품 조회 → 등록 → 상세 → 수정 → AI 표지 저장 → 좋아요 → 내 작품 → 삭제 → 로그아웃. 위 표는 재현 가능한 테스트 기준이며 실행 로그를 대신하지 않습니다.

### 7.3 미션 5·6 — 사용자 정의 예외, 트랜잭션, 전역 예외 처리

**BookNotFoundException.java**

```java
public class BookNotFoundException extends RuntimeException {
    public BookNotFoundException(Long id) {
        super("작품을 찾을 수 없습니다. id: " + id);
    }
}
```

**BookService.java — 조회 및 트랜잭션 핵심 발췌**

```java
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class BookService {
    private final BookRepository bookRepository;
    // 다른 의존성 생략

    public Book findById(Long id) {
        return bookRepository.findById(id)
                .orElseThrow(() -> new BookNotFoundException(id));
    }

    @Transactional
    public BookResponse updateResponse(Long id, BookUpdateRequest request, String userId) {
        Book updated = update(id, request, userId);
        bookRepository.flush();
        return toResponse(updated, userId);
    }
    // 등록, 수정, 삭제 및 공통 처리 메서드 생략
}
```

조회에는 읽기 전용 트랜잭션을 적용하고 등록·수정·삭제에는 쓰기 트랜잭션을 적용했습니다. 작품 수정·삭제 전 소유자 또는 관리자 권한을 확인하고, 실패 시 사용자 정의 예외를 발생시킵니다.

**GlobalExceptionHandler.java — 404 처리**

```java
@ExceptionHandler({BookNotFoundException.class, UserNotFoundException.class})
public ResponseEntity<ApiErrorResponse> handleNotFound(RuntimeException e) {
    return ResponseEntity.status(HttpStatus.NOT_FOUND)
            .body(ApiErrorResponse.of(e.getMessage()));
}
```

**GlobalExceptionHandler.java — 400 처리**

```java
@ExceptionHandler(MethodArgumentNotValidException.class)
public ResponseEntity<ApiErrorResponse> handleInvalidInput(MethodArgumentNotValidException e) {
    Map<String, String> errors = new LinkedHashMap<>();
    for (FieldError fieldError : e.getBindingResult().getFieldErrors()) {
        errors.putIfAbsent(fieldError.getField(), fieldError.getDefaultMessage());
    }
    String msg = errors.isEmpty()
            ? "입력값을 확인해 주세요."
            : errors.values().iterator().next();
    return ResponseEntity.status(HttpStatus.BAD_REQUEST)
            .body(ApiErrorResponse.of(msg, errors));
}
```

`@RestControllerAdvice`로 여러 Controller의 예외를 통합 처리합니다. 입력 오류는 `400`과 필드별 `errors`를 반환하며, 존재하지 않는 작품은 `404`와 `message`를 반환합니다. 내부 스택 트레이스는 서버 로그에 남깁니다.

### 7.4 미션 7 — AI 도서표지 이미지 생성 및 저장

작품을 등록한 뒤 수정 화면에서 두 가지 입력 흐름으로 표지를 만들 수 있습니다. **본문 기반 표지 생성**은 BOOK-07로 본문을 분석해 장르와 요약을 얻은 뒤 BOOK-08을 호출합니다. **장르·요약 기반 표지 생성**은 화면에서 확인하고 편집한 장르와 요약을 사용해 BOOK-08을 호출합니다. 두 흐름 모두 Spring Boot를 통해 처리되며, 이미지 생성 요청에는 제목·작가·장르·요약을 사용합니다. 미리보기에서 저장을 누르면 BOOK-04로 작품의 표지를 갱신합니다.

```mermaid
sequenceDiagram
    actor U as 사용자
    participant R as React
    participant B as Spring Boot
    participant O as OpenAI API
    participant F as 이미지 파일
    participant D as DB
    U->>R: 본문 기반 표지 생성 또는 AI 작품 분석
    R->>B: BOOK-07 POST /books/summary (제목, 본문)
    B->>O: POST /v1/responses
    O-->>B: 분석 결과
    B-->>R: 장르 / 소개 / 요약 / 경고
    opt 장르·요약 기반 표지 생성
        R-->>U: 분석 결과 표시
        U->>R: 장르·요약 확인 및 편집 후 표지 생성
    end
    R->>B: BOOK-08 POST /books/cover/generate (제목, 작가, 장르, 요약)
    B->>B: 로그인 및 관리자 권한 확인
    B->>O: POST /v1/images/generations
    O-->>B: Base64 PNG 이미지
    B-->>R: coverImageDataUrl
    R-->>U: Data URL 표지 미리보기
    U->>R: 표지 저장
    R->>B: PATCH /books/{id} (coverImageUrl)
    B->>B: 인증 및 소유 권한 확인
    B->>F: 원본 PNG / WebP 썸네일 저장
    B->>D: 표지 경로 갱신
    B-->>R: BookResponse (저장 경로)
    R-->>U: 작품 표지 갱신
```

**`useSummaryBookCoverGenerator.js` — 표지 생성 요청 (발췌)**

```javascript
const coverInput = content === undefined
  ? { genre, summary }
  : await summarizeBook({ title, content }, token);
if (!mountedRef.current) return;

const image = await generateBookCover(
  { title, author, genre: coverInput.genre, summary: coverInput.summary },
  token,
);
```

**`booksApi.js` — 표지 단독 저장**

```javascript
export async function saveCover(id, coverImageUrl, token) {
  if (coverImageUrl !== null && !isImageDataUrl(coverImageUrl)) {
    throw new Error('표지 이미지 형식이 올바르지 않습니다', { cause: 'INVALID_IMAGE' });
  }
  return updateBook(id, { coverImageUrl }, token);
}
```

**`BookService.java` — 전달된 표지만 갱신 (발췌)**

```java
if (request.isCoverImageUrlProvided()) {
    updateCover(existing, request.getCoverImageUrl());
}
return bookRepository.save(existing);
```

표지 처리 결과:

- Spring Boot는 구조화된 AI 분석 응답의 필드와 길이를 검증합니다. 표지 생성 프롬프트가 32,000자를 초과하면 `400`을 반환합니다.
- 표지 생성은 현재 관리자에게 허용되며 일반 회원의 요청에는 `403`을 반환합니다. 구독 기반 생성 권한과 요청 한도는 정책 확정 후 적용할 예정입니다.
- Base64 Data URL을 검증하고, 디코딩된 이미지 최대 7 MiB 및 이미지 크기 제한을 적용합니다.
- 원본 PNG, 최대 폭 320px의 WebP 썸네일을 저장하고 DB에는 파일 경로를 기록합니다.
- 목록은 썸네일, 상세·수정 화면은 원본을 활용하며 표지 교체·삭제 시 파일 정리를 트랜잭션과 연동합니다.

### 7.5 추가 구현 및 화면 결과

| 기능 | 구현 내용 |
| --- | --- |
| 메인 | 최근 7일 신작 최대 5개 및 작품 탐색 |
| 전체 작품 | 제목·작가 검색, 최신순·이름순 정렬 |
| 작품 상세 | 소개·본문 열람, 페이지 이동, 좋아요, 소유자·관리자 수정·삭제 |
| 회원 관리 | 회원가입, 아이디 확인, 로그인·로그아웃, 내 정보, 비밀번호 변경, 회원 탈퇴 |
| 내 작품 | 인증된 사용자 작품만 조회 |
| 좋아요 | 회원별 좋아요 등록·취소, 집계 및 화면 상태 동기화 |
| AI 기능 | BOOK-07 작품 분석, BOOK-08 장르·요약 기반 표지 미리보기, BOOK-04 표지 저장 |
| 이미지 | 원본·썸네일 파일 관리, 정적 리소스 제공 |

기존 저장소의 화면 예시 이미지:

| 메인 | 전체 작품 |
| --- | --- |
| ![메인 화면](frontend/docs/assets/readme-screenshots/main-current.png) | ![전체 작품 목록](frontend/docs/assets/readme-screenshots/books-current.png) |

| 작품 등록 | 작품 상세 |
| --- | --- |
| ![작품 등록 화면](frontend/docs/assets/readme-screenshots/book-create-current.png) | ![작품 수정 및 AI 표지 생성 화면](frontend/docs/assets/readme-screenshots/book-edit-ai-cover.png) |

## 8. Frontend

### 8.1 구조

```text
frontend/
├── src/
│   ├── main.jsx                  # 앱 진입점 및 Provider
│   ├── App.jsx                   # 라우팅 및 공통 상태
│   ├── api/client.js             # REST API 공통 모듈
│   ├── pages/                    # 화면별 컴포넌트
│   ├── components/               # 공통 UI
│   ├── features/
│   │   ├── auth/                 # 인증 API 및 상태
│   │   ├── books/                # 작품 API, 훅 및 컴포넌트
│   │   └── OpenAI_Integration/   # AI 분석 및 표지 생성
│   ├── styles/                   # 화면 스타일
│   └── utils/                    # 입력 검증 및 공통 유틸
├── server/                       # 기존 json-server 개발 환경
├── docs/                         # 화면 및 API 관련 문서
├── package.json
└── vercel.json                   # SPA 배포 설정
```

### 8.2 주요 화면 경로

| 경로 | 역할 |
| --- | --- |
| `/main` | 메인 및 신작 |
| `/books` | 전체 작품 목록 |
| `/books/:id` | 작품 상세 |
| `/books/new` | 작품 등록 |
| `/books/:id/edit` | 작품 수정 및 AI 기능 |
| `/login`, `/signup` | 로그인·회원가입 |
| `/mypage`, `/my-books` | 내 정보 및 내 작품 |

### 8.3 핵심 모듈

- `api/client.js`: Base URL, Bearer 인증, HTTP 오류 및 204 응답 처리, 이미지 URL 변환
- `features/books/api/booksApi.js`: CRUD, 내 작품, BOOK-08 표지 생성, BOOK-04 표지 저장 및 좋아요 API
- `features/books/hooks/useBooks.js`: 목록·상세·내 작품 상태 관리, 좋아요 요청 중복 방지 및 응답 순서 관리
- `features/auth/`: 회원 API, 로그인 상태 및 입력 검증
- `features/OpenAI_Integration/`: BOOK-07 작품 분석 요청, 분석·표지 생성 훅, 미리보기 컴포넌트

### 8.4 개발 명령

| 명령 | 설명 |
| --- | --- |
| `npm ci` | 의존성 설치 |
| `npm run dev` | 개발 서버 |
| `npm run build` | 배포용 빌드 |
| `npm run preview` | 빌드 결과 확인 |
| `npm run lint` | ESLint 검사 |
| `npm run server` | 이전 json-server 호환 개발 서버 |

자세한 내용은 [Frontend README](frontend/README.md) 및 [폴더 구조](frontend/docs/STRUCTURE.md)를 참고합니다.

## 9. Backend

### 9.1 패키지 구조

```text
backend/
├── build.gradle
├── src/main/
│   ├── java/com/aivle/bookapp/
│   │   ├── BookappApplication.java
│   │   ├── client/           # OpenAIClient
│   │   ├── config/           # WebConfig, PasswordConfig, RestClientConfig, OpenAiKeyCheck
│   │   ├── auth/             # 인증 인터셉터, 세션, ArgumentResolver
│   │   ├── domain/           # JPA Entity
│   │   ├── dto/              # 요청 및 응답
│   │   ├── repository/       # JPA Repository
│   │   ├── service/          # 비즈니스 로직 및 트랜잭션
│   │   ├── controller/       # REST Controller
│   │   ├── exception/        # 사용자 정의 예외 및 전역 처리
│   │   ├── utils/image/      # CoverUtil
│   │   └── utils/validation/ # 사용자 정의 검증
│   └── resources/
│       ├── application.yaml
│       ├── data.sql
│       └── db/postgresql/
└── src/test/                 # 서비스, 인증, 영속성, 예외 및 이미지 테스트
```

### 9.2 데이터 및 인증 정책

- 로컬 H2, 배포 PostgreSQL 프로필 분리
- 로그인 세션 토큰 SHA-256 해시 저장, 만료 검사, 기본 TTL 1시간
- 비밀번호 해시 및 회원별 권한 검증
- 목록 조회의 좋아요 집계 및 요청 회원의 좋아요 여부 일괄 조회
- 표지 정적 경로 제공 및 캐싱, 파일 경로 검증

### 9.3 개발 및 테스트 명령

```bash
cd backend
./gradlew test
./gradlew bootJar
./gradlew bootRun
```

Windows에서는 `./gradlew` 대신 `.\gradlew.bat`를 사용합니다.

저장소에는 `BookAiServiceTest`, `BookServiceTests`, `BookcoverServiceTest`, `BookLikeServiceTest`, `GlobalExceptionHandlerTest`, `AuthSessionFlowTests`, `LoginSessionPersistenceTests`, `CoverUtilTest`, `ValidationRulesTest` 등 테스트 코드가 포함되어 있습니다.

자세한 설정 및 실행 방법은 [Backend README](backend/README.md)를 참고합니다.

## 10. 고도화 및 확장 방향

현재 구현 범위를 기반으로 다음과 같은 서비스 확장 방향을 설정했습니다. 아래 내용은 조별산출물의 고도화 전략이며 핵심 미션의 구현 결과와 구분합니다.

| 방향 | 확장 내용 | 기대 효과 |
| --- | --- | --- |
| AI 번역 | 작품 본문의 다국어 번역 및 언어별 제공 | 해외 독자 유입, 글로벌 시장 확대 |
| 동시성 처리 | 여러 기기에서 동시에 좋아요·작품 수정·표지 교체 시 데이터 정합성 강화 | 중복 처리 및 파일 교체 충돌 감소 |
| 장르 생성 및 표기 | 현재 AI 분석으로 생성하는 장르를 작품에 저장하고 태그·검색·추천과 연결 | 취향 기반 작품 탐색 및 추천 |
| 목차형 뷰어 | 장문 콘텐츠를 회차·목차로 구분하고 탐색 기능 제공 | 긴 작품의 가독성 및 독서 편의 향상 |
| 신고 기능 | 작품 신고 및 관리자 검토, 댓글 도입 시 댓글 신고로 확장 | 안전한 창작·독서 환경 조성 |
| 작가 구독 및 후원 | 작가 멤버십과 독자 후원 및 정산 체계 | 지속적인 창작 활동과 수익 모델 구축 |

## 11. 관련 문서

| 문서 | 내용 |
| --- | --- |
| [Frontend README](frontend/README.md) | 프론트엔드 상세 가이드 |
| [Backend README](backend/README.md) | 백엔드 상세 가이드 |
| [ERD 설계서](docs/Book_ERD.md) | 데이터 모델 및 관계 정의 |
| [API 정의서](docs/Book_API_Spec.md) | 요청·응답 및 API 계약 |
| [배포 가이드](docs/deployment-guide.md) | Railway / Vercel 구축 및 재배포 |
| [Frontend 구조](frontend/docs/STRUCTURE.md) | 컴포넌트 및 폴더 구조 |
| [Frontend API 문서](frontend/docs/API.md) | 기존 화면별 API 계약 참고 |
