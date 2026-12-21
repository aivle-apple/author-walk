# 작가의 산책 | AI 표지 저장소를 EFS에서 S3로 전환하는 방안

[기존 AWS 아키텍처](https://github.com/aivle-apple/author-walk/blob/cb4d2aab60ab58f6eca819a64af331b74c1cb8c0/docs/Architecture.md) · 2026-12-21 · 설계 제안

**제안은 표지 원본과 썸네일을 전용 S3 버킷에 저장하고, 작품 DB의 기존 경로를 유지하는 것이다.** 먼저 저장·조회·삭제가 정상 동작하는지 확인한다. 이후 공개 표지 요청이 많아지면 CloudFront를 연결해 EC2를 거치지 않고 이미지를 제공한다.

기존 문서의 EFS는 구축 계획이다. 실제 운영 중인 EFS나 이전할 파일이 있다고 가정하지 않는다.

## 1. 무엇이 달라지나

| 구분 | 기존 최종 설계 | S3 전환안 |
|---|---|---|
| 회원·세션·작품·좋아요 | RDS PostgreSQL | 유지 |
| 표지 원본·썸네일 | EC2가 함께 쓰는 EFS 폴더 | 표지 전용 비공개 S3 버킷 |
| 작품에 기록하는 값 | 원본과 썸네일의 상대 경로 | 동일한 경로 유지 |
| 표지 조회 | Spring Boot가 폴더에서 읽어 응답 | 1단계는 Spring Boot가 S3에서 읽어 응답하고, 2단계는 CloudFront가 제공 |
| 배포 파일 | CodeBuild → 배포용 S3 → CodeDeploy Agent | 기존 버킷과 배포 절차 유지 |
| 확장·운영 | ALB, Auto Scaling, CloudWatch | 기존 구성에 표지 저장·조회 오류 관측 추가 |

배포용 버킷과 표지용 버킷을 분리하면 배포 파일 정리 정책이 사용자 이미지에 적용되는 일을 막을 수 있다. AI 생성 요청은 계속 Spring Boot에서 OpenAI로 보낸다. 사용자가 저장을 확정한 표지만 영구 보관한다.

### S3로 바꾸면 얻는 이점

사용자는 두 방식에서 똑같이 표지를 저장하고 조회한다. 두 방식 모두 AWS에 이미지를 보관하며, 차이는 서버가 표지를 읽고 쓰는 방식과 이미지 응답 경로에 있다.

- **EC2 확장과 교체가 간단해진다.** EFS 방식에서는 새 EC2도 같은 공유 파일 시스템을 마운트해야 한다. S3 방식에서는 시작 템플릿의 IAM 인스턴스 프로파일과 버킷 설정을 받은 새 EC2가 S3 API로 같은 객체를 읽고 쓴다. 표지용 EFS 마운트와 마운트 실패 처리가 줄어든다.
- **공개 표지 조회를 EC2에서 분리할 수 있다.** 1단계에서는 Spring Boot가 이미지 응답을 전달한다. 2단계에서 CloudFront를 연결하면 브라우저가 CloudFront로 접속하고, 캐시에 없을 때 CloudFront가 S3에서 가져온다. 표지 조회가 많아질 때 ALB와 EC2의 이미지 전송 부담을 줄일 수 있다. [CloudFront의 콘텐츠 전송 방식](https://docs.aws.amazon.com/AmazonCloudFront/latest/DeveloperGuide/HowCloudFrontWorks.html)
- **이번 배포에서 변경 범위가 다르다.** EFS는 공유 폴더를 연결하고 `COVERS_DIR`를 지정해 기존 코드를 쓸 수 있다. S3를 도입하려면 백엔드의 표지 저장·조회·삭제를 S3 API에 연결해야 한다. 두 방식의 비용은 아래 판단 기준으로 비교한다.

## 2. 기존 구성에서 EFS를 선택한 이유

5차에서는 Railway Volume을 서버 폴더처럼 사용했다. 6차 원안은 EFS를 각 EC2의 `/data`에 연결하고 `COVERS_DIR=/data/covers`로 지정한다. 기존 파일 처리 코드를 유지하면서 어느 서버에서나 같은 이미지를 읽을 수 있다.

```mermaid
flowchart TD
    U["사용자"] --> ALB["ALB"]
    ALB --> A["EC2 1 · Nginx와 Spring Boot"]
    ALB --> B["EC2 2 · Nginx와 Spring Boot"]
    A --> DB[("RDS · 작품과 표지 경로")]
    B --> DB
    A --> FS[("EFS · 원본과 썸네일")]
    B --> FS
```

서버가 늘어날 때마다 EFS 연결과 쓰기 권한을 확인해야 한다. 연결에 실패한 서버가 같은 이름의 로컬 폴더에 저장하면 다른 서버에서는 표지가 보이지 않는다. 이 때문에 원안에서는 마운트 실패 시 앱 기동을 중단한다.

## 3. S3 전환 후 저장과 조회

아래 그림은 선택 사항인 CloudFront까지 적용한 모습이다. 화살표는 요청 방향을 나타낸다.

```mermaid
flowchart TD
    U["사용자 브라우저"] -->|작품 조회와 표지 저장| LB["ALB"]
    LB --> APP["EC2 그룹 · Nginx와 Spring Boot"]
    APP -->|표지 생성 요청| AI["OpenAI"]
    APP -->|작품과 경로 기록| DB[("RDS PostgreSQL")]
    APP -->|원본과 썸네일 업로드| IMG[("표지 전용 S3")]
    U -->|공개 표지 조회| CDN["CloudFront"]
    CDN -->|캐시에 없을 때 읽기| IMG
```

**저장 예시** — 새 UUID를 발급해 두 파일을 만든다. 작품 목록은 작은 썸네일을, 상세 화면은 원본을 사용한다.

| 용도 | DB와 기존 API의 상대 경로 | S3 객체 키 |
|---|---|---|
| 상세 화면 | `/covers/{uuid}/original.png` | `covers/{uuid}/original.png` |
| 작품 목록 | `/covers/{uuid}/thumbnail.webp` | `covers/{uuid}/thumbnail.webp` |

DB 경로에서 맨 앞의 슬래시만 제거하면 S3 객체 키가 된다. 버킷 이름과 CDN 도메인은 설정으로 관리한다. 만료되는 서명 URL은 DB에 저장하지 않는다.

**1단계 · 저장소 전환** — 기존 `/covers/...` 요청을 Spring Boot가 받아 S3 객체를 스트리밍한다. 기존 화면과 주소를 유지하기 쉽다. 이 단계에서는 이미지 응답이 계속 EC2를 거친다.

**2단계 · 공개 이미지 전송 분리** — 프론트엔드가 표지 경로 앞에 CloudFront 도메인을 붙인다. 브라우저는 CloudFront로 이미지를 요청하고, 캐시에 없을 때만 CloudFront가 S3에서 가져온다. 로그인과 작품 API는 기존 ALB 경로를 사용한다. 비공개 표지는 권한 검사 후 서명 URL을 발급하거나 기존 인증 경로로 제공한다.

## 4. 팀 작업 순서

| 순서 | 담당 | 작업과 확인 사항 |
|---|---|---|
| 1 | 인프라 | 실습 계정에서 S3와 IAM 역할 사용 가능 여부를 확인한다. 표지 전용 버킷을 만들고 퍼블릭 액세스 차단을 유지한다. |
| 2 | 인프라 | EC2 인스턴스 역할에 해당 버킷의 `covers/*` 객체에 대한 `GetObject`, `PutObject`, `DeleteObject` 권한을 부여한다. 새 인스턴스에도 역할이 적용되고 S3에 연결되는지 확인한다. |
| 3 | 백엔드 | AWS SDK for Java 2.x S3 모듈을 추가한다. 환경 설정으로 기존 파일 방식과 S3 방식을 선택하도록 구현한다. |
| 4 | 백엔드 | 저장과 삭제를 저장소별로 분리한다. 기존 URL 검증을 유지하고 S3 조회 시 PNG와 WebP에 맞는 응답 형식을 지정한다. |
| 5 | 데이터·QA | 기존 표지가 있다면 아래 절차로 복사하고 검증한다. 신규 환경은 샘플 작품 한 건으로 시작한다. |
| 6 | 배포 | 테스트 환경에서 S3 방식을 검증한 뒤 전체 EC2와 시작 템플릿에 동일한 설정을 적용한다. 구버전 서버가 남아 있는 동안 표지 변경을 잠시 제한한다. |
| 7 | 프론트·인프라 | 필요하면 CloudFront와 S3 원본 액세스 제어(OAC)를 설정한다. 공개 표지 조회만 CDN으로 옮기고 브라우저의 실제 요청 주소를 확인한다. |

### AWS 콘솔 설정 요약

1. **S3에서 표지 전용 버킷 생성** → `S3 → 버킷 → 버킷 만들기`에서 EC2와 같은 리전에 범용 버킷을 생성한다. 퍼블릭 액세스 차단과 기본 암호화(SSE-S3)를 켜고, 버킷 이름과 리전을 기록한다. [S3 버킷 생성](https://docs.aws.amazon.com/AmazonS3/latest/userguide/create-bucket-overview.html)
2. **EC2 인스턴스 역할에 권한 추가** → `IAM → 역할`에서 CodeDeploy Agent가 사용하는 기존 EC2 인스턴스 역할에 `arn:aws:s3:::<표지버킷>/covers/*`의 `s3:GetObject`, `s3:PutObject`, `s3:DeleteObject`를 허용하는 정책을 추가한다. 기존 EC2와 Auto Scaling 시작 템플릿에 해당 인스턴스 프로파일이 적용되어 있는지 확인한다. [EC2 IAM 역할 연결](https://docs.aws.amazon.com/AWSEC2/latest/UserGuide/attach-iam-role.html)
3. **백엔드에 설정 연결** → 아래 S3 저장 기능을 구현한 뒤 EC2 실행 환경에 `COVER_STORAGE=s3`, `COVER_BUCKET=<표지버킷>`, `AWS_REGION=<리전>`을 설정한다. 표지 한 건을 저장해 버킷의 `covers/` 아래에 원본과 썸네일이 생기고, 다른 EC2에서도 조회되는지 확인한다.
4. **CloudFront 연결(선택)** → 공개 표지를 CDN으로 제공할 때 `CloudFront → 배포 생성`에서 표지 버킷을 원본으로 지정하고 OAC를 사용한다. 버킷 정책에서 해당 배포에 공개 표지 객체의 읽기 권한을 부여하고, 프런트엔드의 공개 표지 요청을 CloudFront 도메인으로 보낸다. [CloudFront의 S3 원본 접근 설정](https://docs.aws.amazon.com/AmazonCloudFront/latest/DeveloperGuide/private-content-restricting-access-to-s3.html)

### 코드 변경 지점

아래 파일은 기존 코드다. 설정 이름과 저장소 분리 방식은 구현 제안이다.

| 파일 | 변경 내용 |
|---|---|
| [CoverUtil.java](https://github.com/aivle-apple/author-walk/blob/cb4d2aab60ab58f6eca819a64af331b74c1cb8c0/backend/src/main/java/com/aivle/bookapp/utils/image/CoverUtil.java) | 이미지 검증·변환·UUID 생성은 유지한다. 폴더에 파일을 쓰고 지우는 부분을 별도 저장소 구현으로 분리한다. |
| [BookService.java](https://github.com/aivle-apple/author-walk/blob/cb4d2aab60ab58f6eca819a64af331b74c1cb8c0/backend/src/main/java/com/aivle/bookapp/service/BookService.java) | 저장 실패 시 신규 파일 정리, DB 커밋 후 이전 표지 삭제 순서를 유지한다. |
| [WebConfig.java](https://github.com/aivle-apple/author-walk/blob/cb4d2aab60ab58f6eca819a64af331b74c1cb8c0/backend/src/main/java/com/aivle/bookapp/config/WebConfig.java) | 파일 방식에서만 기존 정적 폴더 매핑을 사용한다. S3 방식에는 조회 처리기를 추가하고 기존 UUID와 파일명 제한을 유지한다. |
| [application.yaml](https://github.com/aivle-apple/author-walk/blob/cb4d2aab60ab58f6eca819a64af331b74c1cb8c0/backend/src/main/resources/application.yaml) · [build.gradle](https://github.com/aivle-apple/author-walk/blob/cb4d2aab60ab58f6eca819a64af331b74c1cb8c0/backend/build.gradle) | 예시 설정 `COVER_STORAGE`(file 또는 s3), `COVER_BUCKET`, `AWS_REGION`과 S3 의존성을 추가한다. 기존 `COVERS_DIR`는 파일 방식에서 사용한다. |

**교체·삭제 시 주의점** — S3 업로드와 DB 변경은 하나의 트랜잭션으로 묶이지 않는다. 새 UUID로 원본과 썸네일을 모두 올린 뒤 DB 경로를 바꾼다. 두 번째 업로드나 DB 저장이 실패하면 새로 올린 객체만 정리한다. DB 커밋 후 이전 객체 두 개를 삭제하고, 삭제 실패는 기록해 재시도한다. 새 UUID 덕분에 표지 교체 직후에도 이전 캐시와 주소가 겹치지 않는다. 즉시 공개를 중단해야 하는 표지는 CDN 캐시 무효화도 검토한다.

## 5. 기존 이미지 이전과 복구

1. **대상 확인** — DB가 참조하는 원본과 썸네일 경로를 추출한다. 실제 파일이 있는 Railway Volume, EC2 또는 EFS에서 누락 여부를 대조한다.
2. **복사** — 기존 파일을 유지하면서 `/data/covers/{uuid}/...`를 `s3://<표지버킷>/covers/{uuid}/...`로 복사한다. 경로와 파일 크기를 비교하고 표본 이미지를 직접 열어 본다.
3. **전환** — 표지 등록·교체·삭제를 잠시 중지하고 변경분을 반영한다. 모든 서버의 저장소 설정을 바꾼 뒤 기존 표지를 조회하고 테스트 표지를 저장한다. 검증 후 쓰기를 재개한다.
4. **복구** — CDN 오류만 있으면 기존 조회 경로로 되돌린다. 저장소까지 복구해야 하면 쓰기를 중지하고 현재 DB가 참조하는 S3 신규 파일을 기존 폴더에 복사·검증한 뒤 파일 방식으로 복귀한다. 검증 기간에는 원본 저장소를 보존한다.

## 6. 기대 효과와 판단 기준

| 항목 | 기대 효과 | 확인 방법 |
|---|---|---|
| 서버 자동 확장 | 표지용 EFS 마운트와 연결 실패 처리가 사라진다. | 새로 생성된 EC2에서 기존 표지를 조회하고 새 표지를 저장한다. |
| 이미지 전송 | CloudFront 적용 시 공개 이미지 요청이 EC2를 거치지 않는다. | 같은 작품 목록에서 브라우저 요청 주소, ALB 요청 수, EC2 전송량을 비교한다. |
| 조회 속도 | 반복 조회 시 가까운 캐시에서 응답할 수 있다. | 동일한 이미지로 첫 요청과 반복 요청의 응답 시간, 캐시 적중 여부를 비교한다. |
| 비용 | 저장 방식에 따라 비용을 줄일 여지가 있다. | 같은 리전·기간·저장량 기준으로 EFS 저장·처리 비용과 S3 저장·요청·전송 및 선택한 CDN 비용을 합산해 비교한다. |

### 완료 체크리스트

- [ ] 이전한 작품의 목록 썸네일과 상세 원본이 모두 표시된다.
- [ ] 한 서버에서 저장한 이미지를 다른 서버와 교체된 서버에서도 읽을 수 있다.
- [ ] 표지 교체 도중 실패해도 기존 이미지가 유지되고 새 파일이 불필요하게 남지 않는다.
- [ ] 표지 삭제 후 원본과 썸네일이 정리되며 익명 사용자의 S3 직접 접근은 차단된다.
- [ ] 배포용 S3와 CodeDeploy는 기존대로 동작하고 재배포 후에도 표지가 유지된다.

**팀 결정 제안** — 2일차 자동 배포와 기본 기능 검증을 우선한다. 저장소 변경은 별도 브랜치에서 검증하고, 3일차 서버 확장 테스트에서 표지 공유까지 확인한다. 일정이 짧고 기존 파일 처리 코드를 그대로 써야 한다면 EFS 원안도 유효하다.

## 참고 자료

- [AWS의 EFS와 S3 비교](https://aws.amazon.com/compare/efs-and-s3/)
- [CloudFront의 콘텐츠 전송 방식](https://docs.aws.amazon.com/AmazonCloudFront/latest/DeveloperGuide/HowCloudFrontWorks.html)
- [CloudFront에서만 S3 원본에 접근하도록 설정하는 방법](https://docs.aws.amazon.com/AmazonCloudFront/latest/DeveloperGuide/private-content-restricting-access-to-s3.html)
