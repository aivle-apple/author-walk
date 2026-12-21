# 작가의 산책 6차 AWS 아키텍처

**2026-12-21 · 5조**　[팀 저장소](https://github.com/aivle-apple/author-walk/tree/dev) · [PR #10 변경 파일](https://github.com/aivle-apple/author-walk/pull/10/files) · 6차 교안 19~22쪽, 41쪽

[구성도 12개 바로가기](#구성도-바로가기) · [최종 AWS 아키텍처](#5-최종-aws-아키텍처) · [팀 검증 기록](#7-팀-검증-기록)

> 각 절에 PNG를 먼저 배치했다. 아래의 Mermaid 항목을 펼치면 연결 관계를 확인할 수 있다. 그림의 점선은 선택 경로를 나타낸다.

## 한눈에 보는 최종 구조

![전체 구성 · 배포 · 사용자 요청 · 운영](../assets/architecture/AWS-Architecture.png)

[원본 크기로 보기](../assets/architecture/AWS-Architecture.png) · [구성도 목록](#구성도-바로가기)

<details>
<summary>Mermaid 구성도 펼치기 · 배포 · 사용자 요청 · 운영</summary>

```mermaid
flowchart TD
    GH["GitHub"] --> CP["CodePipeline"] --> CB["CodeBuild"]
    CB --> ART[("S3 · 배포용")]
    CP --> AP["수동 승인 · SNS 알림"]
    AP -->|승인 후| CD["CodeDeploy"]
    CD -.->|배포 지시| EC["EC2 그룹 · Nginx와 Spring Boot"]
    ART -->|Agent가 다운로드| EC
    U["브라우저"] --> LB["ALB"] --> EC
    EC -->|작품과 경로| DB[("RDS PostgreSQL")]
    EC -->|이미지 읽기와 쓰기| IMG[("S3 · 표지용")]
    EC -->|생성 요청| AI["OpenAI API"]
    U -.->|선택 · 공개 표지| CDN["CloudFront"]
    CDN -.->|캐시 미스 · OAC| IMG
    PARAM["Parameter Store"] -->|초기 설정| EC
    EC -->|CPU| CW["CloudWatch"]
    CW -->|목표 50%| ASG["Auto Scaling · 2~4대"]
    ASG -->|서버 수 조정| EC
    CW -.->|장애 경보| SNS["SNS 이메일"]
    classDef data fill:#DCFCE7,stroke:#16A34A,color:#14532D
    class ART,DB,IMG data
```

</details>

**목표 구성**　배포 파일은 기존 CodePipeline 아티팩트 버킷에 유지한다. 여러 EC2가 함께 읽는 AI 표지 원본과 썸네일은 별도 비공개 S3 버킷에 저장하는 구성을 목표로 한다. 회원·작품·세션과 표지 경로는 RDS PostgreSQL에서 공유한다.

| 구분 | 확인한 상태 | 다음 확인 사항 |
|---|---|---|
| 현재 배포 코드 | EC2의 로컬 폴더에 표지를 저장한다. DB 연결값이 없으면 로컬 프로필로 시작한다. | 단일 EC2에서 상태 검사와 실제 DB 연결을 각각 확인한다. |
| PR #10 · 검토 시점 미병합 | 이미지 변환과 저장을 분리한다. 구현체는 로컬 디스크를 쓴다. | 저장·삭제 인터페이스와 조회 경로를 구분한다. |
| 다중 서버 목표 | 공유 RDS와 표지 전용 S3를 사용한다. 기존 EFS 마운트 계획을 대체한다. | S3 구현과 데이터 이전 후 서로 다른 서버에서 검증한다. |
| 선택 사항 | 공개 표지에 CloudFront를 붙인다. | 전송량과 응답 시간을 비교해 적용 여부를 정한다. |

**Mermaid 범례** · 파랑은 애플리케이션, 주황은 인프라·배포, 초록은 저장소·복구 완료, 보라는 승인·모니터링, 빨강은 실패·중단을 나타낸다. 점선의 의미는 각 화살표에 표시했다.

**구성도 읽는 순서**

1. **빌드와 배포** — CodeBuild가 배포용 S3에 결과물을 보관한다. 운영자가 CodePipeline에서 승인하면 CodeDeploy가 EC2를 한 대씩 배포한다.
2. **서비스 요청** — ALB가 정상 서버에 요청을 분산한다. 두 가용 영역의 EC2는 RDS와 표지용 S3를 공유한다. 점선은 공개 표지에 적용할 수 있는 CloudFront 경로다.
3. **서버 설정과 운영** — EC2가 시작할 때 Parameter Store에서 설정을 읽는다. Auto Scaling은 평균 CPU 50%를 목표로 2~4대를 유지한다. CloudWatch 경보와 SNS 알림은 별도 설정한다.

| 오늘의 질문 | 새로 사용하는 서비스 | 성공하면 보이는 결과 |
|---|---|---|
| 1일차 · 내 코드가 빌드되나? | CodePipeline이 순서를 관리하고 CodeBuild가 명령을 실행한다. | S3에 실행 파일 묶음이 생긴다. |
| 2일차 · 웹에서 열리나? | CodeDeploy가 EC2 가상 서버에 파일을 설치한다. | EC2 주소에서 새 버전이 열린다. |
| 3일차 · 서버가 여러 대여도 되나? | ALB가 요청을 나누고 ASG가 서버 수를 조절한다. | ALB 주소 하나에서 두 서버의 응답을 확인한다. |
| 4일차 · 누가 배포를 결정하고 어떻게 복구하나? | SNS가 알리고 운영자가 승인한다. | 거부하면 기존 버전이 유지되고 실패하면 복구 기록이 남는다. |

**범위**　교안의 VPC·EC2 실습을 기준으로 작성한 설계와 검증 계획이다. 표지 저장소 구현과 AWS 운영 환경의 적용 여부는 별도로 확인한다.

## 구성도 바로가기

| 단계 | 본문과 Mermaid | 고해상도 그림 |
|---|---|---|
| 전체 구성 | [배포 · 사용자 요청 · 운영](#한눈에-보는-최종-구조) | [PNG 열기](../assets/architecture/AWS-Architecture.png) |
| 5차 기준 | [Vercel과 Railway에서 운영하던 서비스](#0-5차-기존-아키텍처) | [PNG 열기](../assets/architecture/previous-architecture.png) |
| 1일차 | [GitHub에서 배포용 S3까지](#1-1일차-ci-자동-빌드) | [PNG 열기](../assets/architecture/day-1-ci-build.png) |
| 2일차 | [단일 EC2 배포와 상태 검사](#2-2일차-ec2-자동-배포) | [PNG 열기](../assets/architecture/day-2-ec2-deployment.png) |
| 접속 경로 | [EC2 직접 접속과 ALB 접속](#네트워크와-보안-그룹) | [PNG 열기](../assets/architecture/network-access.png) |
| 표지 저장 | [PR #10과 S3 후속 구현](#표지-저장소-전환) | [PNG 열기](../assets/architecture/cover-storage-transition.png) |
| 표지 조회 | [S3와 선택 사항인 CloudFront](#공개-이미지-전송-최적화) | [PNG 열기](../assets/architecture/cover-delivery.png) |
| 3일차 | [가용 영역 분산과 서버 자동 확장](#3-3일차-고가용성과-자동-확장) | [PNG 열기](../assets/architecture/day-3-auto-scaling.png) |
| 4일차 | [승인 · 롤백 · 서버 교체](#4-4일차-운영-자동화와-장애-대응) | [PNG 열기](../assets/architecture/day-4-operations-and-recovery.png) |
| 최종 구성 1 | [작품과 AI 표지의 저장 경로](#사용자-요청과-공유-저장소) | [PNG 열기](../assets/architecture/final-user-requests-and-storage.png) |
| 최종 구성 2 | [승인과 순차 배포](#빌드-승인-배포) | [PNG 열기](../assets/architecture/final-build-approval-and-deployment.png) |
| 최종 구성 3 | [CPU 목표 추적과 장애 알림](#자동-확장과-모니터링) | [PNG 열기](../assets/architecture/final-scaling-and-monitoring.png) |

[팀 준비](#팀-준비) · [일차별 구축 범위](#6-일차별-구축-범위) · [팀 검증 기록](#7-팀-검증-기록) · [문제 해결](#문제가-생기면-어디부터-볼까) · [참고 자료](#참고-자료)

## 팀 준비

1. **같은 환경 확인** — 콘솔의 계정 ID와 리전을 대조한다. 서로 같은 팀 리소스를 조회·수정할 권한이 있는지 확인한다. 계정이 다르면 교육 담당자가 허용한 팀 계정이나 역할을 사용한다. 계정 비밀번호와 개인키는 공유하지 않는다.
2. **이름 통일** — 오하이오 리전(`us-east-2`)에서 팀 리소스 `aw5-pipeline`, `aw5-app`, `aw5-dg`, `aw5-alb`, `aw5-tg`를 구분한다. 아래 태그 예시는 실제 배포 그룹 필터와 대조한다.
3. **공유 기록** — 리전, 저장소와 대상 브랜치, VPC ID, 서로 다른 AZ의 서브넷 두 개, 파이프라인 이름, ALB DNS 이름을 팀 문서에 적는다. 비밀번호·토큰·AI 키는 기록하지 않는다.
4. **비용과 권한 확인** — RDS, S3, ALB, EC2, 퍼블릭 IPv4 등은 비용이 발생할 수 있다. 실습 계정에서 금지된 서비스를 우회하지 않는다. 사용이 어려우면 접근이 허용된 공유 DB·파일 저장소를 먼저 확정한다.

### 6명 역할 분담 예시

| 담당 | 먼저 할 일 | 다음 담당자에게 전달할 정보 |
|---|---|---|
| 1 · PM 겸 통합 검증 | 배포 대상 기능, 일정, 변경 승인 담당 확정 | 당일 합격 기준과 시연 순서 |
| 2 · 배포 환경 | EC2, IAM, 보안 그룹, 시작 템플릿, ALB, ASG | VPC·대상 그룹·ASG 이름 |
| 3 · CI/CD | GitHub 연결, buildspec, CodeDeploy 연동, SNS | 빌드 결과물 경로와 실행 ID |
| 4 · 프론트엔드 | API 주소와 화면 버전, 새로고침 확인 | 테스트 화면과 재현 순서 |
| 5 · 백엔드·데이터 | DB 스키마, CoverStorage, S3 저장·조회·삭제 | 버킷과 키 규칙, 설정 이름, 테스트 작품 ID |
| 6 · QA·운영 | 부하·롤백·인스턴스 교체 검증 | 시각, 기대 결과, 실제 결과, 캡처 |

**공통 실습**  첫날에는 6명 모두 Source와 Build를 직접 구성한다. 조별 파이프라인을 고른 뒤 공동 설정은 담당자 한 명씩 변경하고 다른 한 명이 결과를 확인한다.

## 0. 5차 기존 아키텍처

![5차 기준 · Vercel과 Railway에서 운영하던 서비스](../assets/architecture/previous-architecture.png)

[원본 크기로 보기](../assets/architecture/previous-architecture.png) · [구성도 목록](#구성도-바로가기)

<details>
<summary>Mermaid 구성도 펼치기 · Vercel과 Railway에서 운영하던 서비스</summary>

```mermaid
flowchart TD
    accTitle: 5차 서비스 구성과 AI 요청 경로
    accDescr: Vercel의 React가 Railway의 Spring Boot API를 호출한다. Spring Boot는 PostgreSQL, 표지 볼륨, OpenAI API에 연결된다.
    U["사용자 브라우저"] -->|화면| FE
    subgraph V["Vercel"]
        FE["React + Vite"]
    end
    subgraph R["Railway"]
        BE["Spring Boot"]
        DB[("PostgreSQL")]
        VOL[("Volume · 표지 이미지")]
        BE -->|회원·작품·세션| DB
        BE -->|표지 저장| VOL
    end
    FE -->|REST API| BE
    BE -->|AI 분석·표지 생성| AI["OpenAI API"]
    class FE,BE,AI app
    class DB,VOL data
    classDef app fill:#DBEAFE,stroke:#2563EB,color:#172554
    classDef data fill:#DCFCE7,stroke:#16A34A,color:#14532D
```

</details>

Vercel에서 React 화면을 제공하고 Railway에서 Spring Boot와 PostgreSQL을 운영한다. React가 표지 생성을 요청하면 Spring Boot가 OpenAI API를 호출한다. 사용자가 표지를 저장하면 Spring Boot가 이미지 파일을 Railway Volume에 저장한다.

**먼저 해 볼 일**  5차에서 테스트 계정으로 로그인하고 샘플 작품 한 건과 표지를 저장한다. 작품 ID와 화면을 기록한다. AWS에서도 같은 동작을 반복해 이전과 비교한다. 새 DB에는 기존 Railway 데이터가 자동으로 복사되지 않는다.

## 1. 1일차 CI 자동 빌드

![1일차 · GitHub에서 배포용 S3까지](../assets/architecture/day-1-ci-build.png)

[원본 크기로 보기](../assets/architecture/day-1-ci-build.png) · [구성도 목록](#구성도-바로가기)

<details>
<summary>Mermaid 구성도 펼치기 · GitHub에서 배포용 S3까지</summary>

```mermaid
flowchart TD
    accTitle: 1일차 CI 빌드와 아티팩트 생성
    accDescr: GitHub 커밋을 받은 CodePipeline이 CodeBuild를 실행한다. React 정적 파일과 Spring Boot 실행 JAR를 S3에 저장한다.
    GH["GitHub 팀 저장소"] -->|커밋 감지| SRC
    subgraph PIPE["AWS CodePipeline"]
        SRC["Source · CodeConnections"] --> CB["CodeBuild · buildspec.yml"]
        CB --> FE["React · npm ci, npm run build"]
        CB --> BE["Spring Boot · Gradle test, bootJar"]
    end
    FE -->|React 정적 파일| S3[("S3 · 빌드 아티팩트")]
    BE -->|실행 JAR| S3
    CB -->|배포 설정과 훅| S3
    CB -.->|빌드 로그| LOG["CloudWatch Logs"]
    class SRC,CB aws
    class FE,BE app
    class S3 data
    classDef app fill:#DBEAFE,stroke:#2563EB,color:#172554
    classDef aws fill:#FFEDD5,stroke:#EA580C,color:#7C2D12
    classDef data fill:#DCFCE7,stroke:#16A34A,color:#14532D
```

</details>

**목표**는 팀 저장소에 코드를 올리면 테스트와 빌드가 자동으로 실행되고 배포용 파일이 생성되는 것이다.

### 콘솔에서 따라 하기

1. **GitHub** → 팀 저장소와 배포 브랜치를 정한다. `main`이 실제로 있는지 확인한다. 기존 저장소의 `dev`를 그대로 연결하면 그 브랜치의 변경이 빌드를 시작한다.
2. **CodePipeline → 파이프라인 생성 → Source** → GitHub 연결을 승인하고 상태가 `Available`인지 확인한다. 저장소와 브랜치를 선택한다.
3. **Build → CodeBuild 프로젝트 생성** → 관리형 Linux 환경을 고르고 Java 17과 프로젝트의 Vite 버전에 맞는 Node.js를 준비한다. `frontend/package-lock.json`이 있어야 `npm ci`를 쓸 수 있다.
4. **빌드 설정** → 루트 `buildspec.yml`에서 `backend`의 `./gradlew test bootJar`, `frontend`의 `npm ci`와 `npm run build`를 실행한다. `VITE_API_URL=/api`는 React를 빌드하기 전에 지정한다.
5. **결과 확인** → 첫날은 Deploy 단계를 건너뛴다. 선택한 브랜치에 테스트 커밋을 올리고 실행 상세에서 커밋 ID와 빌드 로그를 확인한다. 아티팩트는 다음 단계로 넘기는 파일 묶음이다. 실행 JAR 하나만 포함하고 `-plain.jar`는 제외한다.

**막히면**  Source에서 멈추면 GitHub 연결과 선택 브랜치를, Build에서 멈추면 최초 실패 명령과 실행 디렉터리를 본다. 앱의 비밀값은 프론트엔드 빌드 변수에 넣지 않는다.

### 저장소에서 확인할 빌드 설정

| 파일 또는 설정 | 작업 |
|---|---|
| `buildspec.yml` | 루트 파일에서 테스트·빌드 후 `dist/`에 배포 파일을 모은다. |
| `frontend/.env` 또는 CodeBuild 환경변수 | 빌드 시 `VITE_API_URL=/api` 적용 |
| `frontend/src/api/client.js` | 기본 주소와 `/books` 등 기존 요청 경로가 정상적으로 결합되는지 확인 |
| `.gitignore` | 로컬 환경변수 파일과 비밀키 제외 |
| `backend/build.gradle` | Java 17 환경에서 테스트와 실행 JAR 생성 확인 |

팀 파이프라인의 Source에서 실제 브랜치와 커밋 ID를 확인한다. PR 브랜치의 변경은 해당 커밋이 배포 대상에 포함돼야 실행된다.

### 완료 기준

- 새 커밋에서 CodeBuild가 성공한다.
- S3 아티팩트 ZIP에 `backend/app.jar`와 `frontend/index.html`이 포함된다.

## 2. 2일차 EC2 자동 배포

![2일차 · 단일 EC2 배포와 상태 검사](../assets/architecture/day-2-ec2-deployment.png)

[원본 크기로 보기](../assets/architecture/day-2-ec2-deployment.png) · [구성도 목록](#구성도-바로가기)

<details>
<summary>Mermaid 구성도 펼치기 · 단일 EC2 배포와 상태 검사</summary>

```mermaid
flowchart TD
    accTitle: 2일차 EC2 배포와 웹 요청 경로
    accDescr: CodeDeploy가 EC2의 에이전트를 통해 React와 Spring Boot를 배포한다. 브라우저의 요청은 Nginx로 들어간다.
    GH["GitHub"] --> SRC
    subgraph PIPE["AWS CodePipeline"]
        SRC["Source"] --> BUILD["CodeBuild"]
        BUILD --> DEP["CodeDeploy"]
    end
    BUILD --> S3[("S3 아티팩트")]
    S3 -->|배포 파일 다운로드| AG
    subgraph VPC["AWS VPC"]
        subgraph EC["EC2 인스턴스"]
            AG["CodeDeploy Agent"]
            NG["Nginx · 80"]
            FE["React 정적 파일"]
            BE["Spring Boot · 8080"]
            AG --> FE
            AG --> BE
            NG -->|화면| FE
            NG -->|/api/| BE
        end
        BE --> DB[("RDS PostgreSQL · 권장")]
        BE --> LOCAL[("EC2 로컬 표지 · 전환 전")]
    end
    BE -.->|S3 구현 후 로컬 대체| IMG[("S3 표지 전용")]
    SSM["SSM Parameter Store"] -->|User Data| BE
    AG -->|상태 검사| NG
    DEP -.->|배포 · appspec.yml| AG
    U["사용자 브라우저"] -->|HTTP| NG
    BE -->|AI 요청| AI["OpenAI API"]
    class SRC,BUILD,DEP,AG,NG aws
    class FE,BE,AI app
    class DB,LOCAL,IMG,S3 data
    classDef app fill:#DBEAFE,stroke:#2563EB,color:#172554
    classDef aws fill:#FFEDD5,stroke:#EA580C,color:#7C2D12
    classDef data fill:#DCFCE7,stroke:#16A34A,color:#14532D
```

</details>

**목표**는 빌드 결과물을 EC2 한 대에 자동으로 배포하고 실제 웹 화면에서 변경 사항을 확인하는 것이다.

### 콘솔에서 따라 하기

1. **IAM** → 아래 역할을 확인한다. 실습 계정에 제공된 역할이 있다면 그 범위 내에서 사용한다.
2. **EC2 → 인스턴스 시작** → 팀 VPC `aw5-vpc`, 실습용 서브넷, 인스턴스 프로파일, 보안 그룹을 지정한다. `Project=aw5`와 별도로 `Deploy=aw5-day2` 태그를 한 대에만 지정한다.
3. **고급 세부 정보 → 사용자 데이터** → 선택한 운영체제에 맞춰 Java 17, Nginx, CodeDeploy Agent를 설치하고 재부팅 시에도 실행되게 한다. Agent가 AWS 서비스와 통신하고 S3 파일을 읽을 수 있는지 확인한다.
4. **CodeDeploy → 애플리케이션 생성** → 컴퓨팅 플랫폼 EC2/온프레미스, 배포 유형 In-place를 선택한다. 배포 그룹의 EC2 태그는 `Deploy=aw5-day2`로 제한한다. 이날은 한 대라서 재시작 중 짧은 중단이 가능하다.
5. **CodePipeline → 편집 → Deploy 단계 추가** → 입력을 CodeBuild의 출력으로 지정하고 CodeDeploy 애플리케이션과 배포 그룹을 선택한다. 화면 문구를 바꿔 커밋한 뒤 배포 이벤트와 화면을 대조한다.

### 권한은 누가 사용하는가?

| 역할 | 확인할 권한 |
|---|---|
| CodePipeline 서비스 역할 | 연결 사용, 빌드 시작·조회, 배포 시작·조회, 아티팩트 접근, 4일차 SNS 발행 |
| CodeBuild 서비스 역할 | 빌드 입력 읽기, 결과물 쓰기, CloudWatch Logs 기록 |
| CodeDeploy 서비스 역할 | 대상 EC2 조회와 ASG·로드 밸런서 연동 |
| EC2 인스턴스 프로파일 | 배포용 S3 읽기, 필요한 Parameter Store 값 조회, 전환 후 표지용 S3의 제한된 객체 읽기·쓰기·삭제 |

### 네트워크와 보안 그룹

![접속 경로 · EC2 직접 접속과 ALB 접속](../assets/architecture/network-access.png)

[원본 크기로 보기](../assets/architecture/network-access.png) · [구성도 목록](#구성도-바로가기)

<details>
<summary>Mermaid 구성도 펼치기 · EC2 직접 접속과 ALB 접속</summary>

```mermaid
flowchart TD
    USER["팀원 브라우저"] -->|단일 서버 실습| DIR["EC2 주소 · 팀원 공인 IP 허용"]
    USER -->|ALB 전환 후| ALB["aw5-alb · 리스너"]
    ALB --> TG["aw5-tg · 정상 대상"]
    TG --> SG["EC2 보안 그룹 · ALB에서 80 허용"]
    DIR --> NG["Nginx · 80"]
    SG --> NG
    NG -->|화면| FE["React"]
    NG -->|API| BE["Spring Boot · 127.0.0.1:8080"]
    BE --> DB[("RDS · 5432")]
```

</details>

팀 VPC에서 ALB와 EC2의 VPC ID가 일치하는지 확인하고 서브넷별 라우팅을 점검한다. 퍼블릭 구성 예시는 인터넷 게이트웨이로 가는 기본 경로와 EC2 퍼블릭 IPv4를 사용한다. 프라이빗 EC2라면 OpenAI 등 외부 HTTPS 통신을 위한 NAT 또는 승인된 외부 통신 경로가 필요하다. ALB는 EC2의 외부 요청을 대신 보내지 않는다.

| 대상 | 인바운드 규칙 예시 | 적용 시점 |
|---|---|---|
| EC2의 Nginx | TCP 80 · 실습자 IP만 | 2일차 직접 접속 |
| 인터넷용 ALB | 실습 대상 IP에서 HTTP 80, 인증서 설정 시 HTTPS 443 | 3일차 이후 |
| EC2의 Nginx | TCP 80 · 소스를 ALB 보안 그룹으로 교체 | 3일차 이후 |
| Spring Boot | 같은 EC2의 Nginx가 `127.0.0.1:8080`으로 접근 | 외부 8080 개방 불필요 |
| RDS PostgreSQL | TCP 5432 · EC2 보안 그룹만 | RDS 선택 시 |

서버 관리는 가능하면 Session Manager를 쓰고, SSH가 필요하면 22번은 관리자의 IP로 제한한다. HTTP 실습에는 모의 데이터만 쓴다. 실제 비밀번호나 사용자 데이터를 전송하기 전 HTTPS를 적용한다.

**S3 연결**　EC2에서 S3로 HTTPS 443 통신이 가능해야 한다. 사설 서브넷은 같은 리전의 S3 게이트웨이 엔드포인트와 라우팅 테이블 또는 허용된 외부 통신 경로를 확인한다. S3 때문에 EC2 인바운드 포트를 추가할 필요는 없다.

### 배포 파일과 실행 순서

| 파일 | 역할 |
|---|---|
| `appspec.yml` | 배포 파일 위치와 단계별 스크립트를 정의하고 아티팩트 최상위에 포함 |
| `deploy/hooks/stop_server.sh` | 이전 서비스 중지 |
| `deploy/hooks/before_install.sh` · `after_install.sh` | 설치 준비, 권한과 Nginx·systemd 설정 반영 |
| `deploy/hooks/start_server.sh` | bookapp 재시작과 Nginx 설정 반영 |
| `deploy/hooks/validate_service.sh` | 127.0.0.1에서 Nginx를 거쳐 백엔드 확인 |
| `deploy/nginx-bookapp.conf` | 정적 파일과 API 요청 분기 |
| `deploy/user-data.sh` | Java, Nginx, CodeDeploy Agent 설치 및 Parameter Store 설정 조회 |

### 요청 경로

| 브라우저 요청 | 처리 대상 |
|---|---|
| `/` | React 메인 화면 |
| `/api/books` | Spring Boot `/books` |
| `/api/auth/login` | Spring Boot `/auth/login` |
| `/api/covers/...` | Spring Boot `/covers/...` |
| `/api/actuator/health` | Spring Boot `/actuator/health` |

기존 API 경로를 유지하려면 Nginx에서 `/api/`를 제거해 전달한다. 아래 예시의 `proxy_pass` 주소 끝에 있는 슬래시가 중요하다.

```nginx
location /api/ {
    proxy_pass http://127.0.0.1:8080/;
}
    proxy_pass http://127.0.0.1:8080/;
    proxy_set_header Host $host;

**초기 설정**　User Data는 Parameter Store의 `/aw5/` 아래에서 DB 접속 값과 AI 키를 읽고 `/etc/bookapp.env`를 만든다. DB URL이 없으면 로컬 프로필을 사용한다. `jdbc:h2:mem:bookapp` 로그는 메모리 DB를 뜻한다. 상태 검사만으로 RDS 연결까지 확인할 수 없다.

**배포 검증**　`ValidateService`는 `http://127.0.0.1/api/actuator/health`에서 UP 응답을 찾고, 대체 조건으로 `/api/books`의 HTTP 200을 확인한다. 실패 시 EC2에서 아래 세 응답을 비교한다. 8080만 성공하면 Nginx의 포트와 프록시 경로를 먼저 살핀다. 200이어도 작품 목록이 HTML이면 라우팅을 수정한다.

```bash
curl -i http://127.0.0.1:8080/actuator/health
curl -i http://127.0.0.1/api/actuator/health
curl -i http://127.0.0.1/api/books
```

### 5차 앱을 연결할 때 확인할 사항

- **새 PostgreSQL** — `postgres` 프로필의 `ddl-auto: validate`는 기존 테이블을 검사한다. 기존 스키마를 이관하거나 검토한 마이그레이션으로 먼저 생성한다. `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD`는 서버에서 주입한다.
- **표지** — 현재 User Data는 `COVERS_DIR=/opt/bookapp/data/covers`를 지정한다. 단일 서버에서 먼저 저장과 조회를 검증한다. 이 폴더는 서버 간에 공유되지 않으므로 확장 전에 [표지 저장소 전환](#표지-저장소-전환)을 마친다.
- **AI 표지** — `OPENAI_API_KEY`는 백엔드에서만 사용한다. 현재 프론트의 표지 생성 대기는 150초다. ALB 유휴 시간과 Nginx의 기본 읽기 제한은 각각 60초라서 응답 없이 오래 걸리면 중간에 끊길 수 있다. 서버의 AI 클라이언트가 실제로 쓰는 시간 제한부터 확인하고 조정한다.
- **Nginx 보완 예시** — 아래 설정은 위의 간단한 `location /api/` 예시를 대체한다. `server` 블록 안에 두며 정적 파일 루트는 실제 dist 설치 위치에 맞춘다. 이미지 포함 요청의 크기와 응답 시간을 측정해 조정한다. 예를 들어 AI 클라이언트 120초, 프록시 135초, ALB 유휴 145초, 프론트 150초로 시험한다. 각 계층의 시간 측정 방식은 서로 다르다.

```nginx
location / {
    try_files $uri $uri/ /index.html;
}
location /api/ {
    proxy_pass http://127.0.0.1:8080/;
    proxy_set_header Host $host;
    proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
    proxy_read_timeout 135s;
    client_max_body_size 10m;
}
```

### 완료 기준

- 커밋 후 EC2 웹 화면에 새 버전이 표시된다.
- 작품 목록이 JSON으로 반환되고 로그인과 표지 저장이 정상 작동한다.

## 표지 저장소 전환

![표지 저장 · PR #10과 S3 후속 구현](../assets/architecture/cover-storage-transition.png)

[원본 크기로 보기](../assets/architecture/cover-storage-transition.png) · [구성도 목록](#구성도-바로가기)

<details>
<summary>Mermaid 구성도 펼치기 · PR #10과 S3 후속 구현</summary>

```mermaid
flowchart TD
    SVC["작품과 사용자 서비스"] --> CV["CoverUtil · 검증과 변환"]
    CV --> IFACE["CoverStorage · save / delete"]
    IFACE -->|PR 10| LOCAL["LocalCoverStorage"]
    LOCAL --> FS[("서버 디스크")]
    IFACE -.->|후속 구현| REMOTE["S3CoverStorage"]
    REMOTE -->|PutObject / DeleteObject| BUCKET[("표지 전용 S3")]
    WEB["GET /api/covers/…"] --> NG["Nginx · /api 제거"]
    NG -->|로컬 모드| STATIC["정적 파일 매핑"]
    STATIC --> FS
    NG -.->|S3 모드 추가| READ["Spring Boot 조회 처리기"]
    READ -->|GetObject| BUCKET
    classDef data fill:#DCFCE7,stroke:#16A34A,color:#14532D
    class FS,BUCKET data
```

</details>

기존 EFS안은 여러 EC2가 같은 폴더를 마운트해 파일 처리 코드를 재사용하는 방식이었다. 표지는 한 번 생성해 목록과 상세 화면에서 반복해서 읽고, 수정할 때 새 UUID로 교체한다. 이 특성에 맞춰 원본과 썸네일을 각각 하나의 객체로 보관한다. EFS 연결과 마운트 검사는 사라지지만 애플리케이션에 객체 저장·조회·오류 처리가 필요하다.

### PR #10에서 바뀐 부분

[PR #10](https://github.com/aivle-apple/author-walk/pull/10)의 검토 기준은 `feat/cover-storage`의 `cc2c295`다. 작성자는 Gradle 테스트 174개 통과를 보고했다. S3 연동은 별도로 검증해야 한다.

| 구분 | 담당 코드 | 처리 내용 |
|---|---|---|
| PR 변경 | [CoverUtil.java](https://github.com/aivle-apple/author-walk/blob/cc2c295d90c9d4661c8f87e47b7fa32020b67b11/backend/src/main/java/com/aivle/bookapp/utils/image/CoverUtil.java) | 이미지 검증과 PNG·WebP 변환 후 바이트 배열을 저장소에 전달한다. |
| PR 추가 | [CoverStorage.java](https://github.com/aivle-apple/author-walk/blob/cc2c295d90c9d4661c8f87e47b7fa32020b67b11/backend/src/main/java/com/aivle/bookapp/storage/CoverStorage.java) | `save(uuid, pngBytes, webpBytes)`와 `delete(uuid)`를 정의한다. 조회 메서드는 없다. |
| PR 추가 | [LocalCoverStorage.java](https://github.com/aivle-apple/author-walk/blob/cc2c295d90c9d4661c8f87e47b7fa32020b67b11/backend/src/main/java/com/aivle/bookapp/storage/LocalCoverStorage.java) | `app.covers.dir` 아래에 두 파일을 저장한다. 실패한 쓰기를 정리하고 저장 폴더를 벗어나는 경로를 거부한다. |
| 후속 구현 | `S3CoverStorage` | AWS SDK for Java 2.x로 두 객체를 저장·삭제한다. 설정에 따라 로컬과 S3 구현체 중 하나만 등록한다. |
| 후속 구현 | `WebConfig`와 조회 처리기 | 로컬 모드의 정적 폴더 매핑을 유지한다. S3 모드에는 별도 읽기 기능과 HTTP 응답 처리를 구현한다. |

### 두 버킷과 DB의 역할

| 보관 위치 | 내용 | 접근 주체와 정리 기준 |
|---|---|---|
| 배포용 S3 | React·JAR·배포 설정과 훅 | CodePipeline과 CodeBuild가 사용하고 EC2 Agent가 읽는다. 이전 성공 리비전을 보존한다. |
| 표지용 S3 | 원본 PNG와 썸네일 WebP | EC2 애플리케이션이 저장·조회·삭제한다. 배포 정리 작업에서 제외한다. |
| RDS PostgreSQL | 회원·작품·세션·좋아요 및 두 상대 경로 | Spring Boot가 트랜잭션으로 관리한다. 이미지 바이트나 임시 서명 URL을 저장하지 않는다. |

| 용도 | DB와 기존 API의 상대 경로 | S3 객체 키 |
|---|---|---|
| 상세 화면 | `/covers/{uuid}/original.png` | `covers/{uuid}/original.png` |
| 작품 목록 | `/covers/{uuid}/thumbnail.webp` | `covers/{uuid}/thumbnail.webp` |

브라우저에서 `/api/covers/{uuid}/original.png`를 요청하면 Nginx가 `/api`를 제거한다. 백엔드는 UUID와 허용된 파일명을 검사해 `covers/{uuid}/original.png` 키로 읽는다. PNG는 `image/png`, WebP는 `image/webp`로 응답한다.

### AWS 콘솔 설정 요약

1. **S3에서 표지 전용 버킷 생성** → `S3 → 버킷 → 버킷 만들기`에서 EC2와 같은 리전에 범용 버킷을 생성한다. 퍼블릭 액세스 차단과 기본 암호화(SSE-S3)를 켜고, 버킷 이름과 리전을 기록한다. [S3 버킷 생성](https://docs.aws.amazon.com/AmazonS3/latest/userguide/create-bucket-overview.html)
2. **EC2 인스턴스 역할에 권한 추가** → `IAM → 역할`에서 CodeDeploy Agent가 사용하는 기존 EC2 인스턴스 역할에 `arn:aws:s3:::<표지버킷>/covers/*`의 `s3:GetObject`, `s3:PutObject`, `s3:DeleteObject`를 허용하는 정책을 추가한다. 기존 EC2와 Auto Scaling 시작 템플릿에 해당 인스턴스 프로파일이 적용되어 있는지 확인한다. [EC2 IAM 역할 연결](https://docs.aws.amazon.com/AWSEC2/latest/UserGuide/attach-iam-role.html)
3. **백엔드에 설정 연결** → 아래 S3 저장 기능을 구현한 뒤 EC2 실행 환경에 `COVER_STORAGE=s3`, `COVER_BUCKET=<표지버킷>`, `AWS_REGION=<리전>`을 설정한다. 표지 한 건을 저장해 버킷의 `covers/` 아래에 원본과 썸네일이 생기고, 다른 EC2에서도 조회되는지 확인한다.
4. **CloudFront 연결(선택)** → 공개 표지를 CDN으로 제공할 때 `CloudFront → 배포 생성`에서 표지 버킷을 원본으로 지정하고 OAC를 사용한다. 버킷 정책에서 해당 배포에 공개 표지 객체의 읽기 권한을 부여하고, 프런트엔드의 공개 표지 요청을 CloudFront 도메인으로 보낸다. [CloudFront의 S3 원본 접근 설정](https://docs.aws.amazon.com/AmazonCloudFront/latest/DeveloperGuide/private-content-restricting-access-to-s3.html)

위의 S3용 환경변수는 제안한 이름이다. `application.yaml`, SDK 의존성, User Data와 시작 템플릿을 함께 변경해야 한다. 환경변수만 추가해도 PR #10의 기본 구현은 로컬 파일을 사용한다. EC2 역할로 임시 자격 증명을 받아 사용한다.

### 교체 실패와 데이터 이전

**교체·삭제 시 주의점** — S3 업로드와 DB 변경은 하나의 트랜잭션으로 묶이지 않는다. 새 UUID로 원본과 썸네일을 모두 올린 뒤 DB 경로를 바꾼다. 두 번째 업로드나 DB 저장이 실패하면 새로 올린 객체만 정리한다. DB 커밋 후 이전 객체 두 개를 삭제하고, 삭제 실패는 기록해 재시도한다. 새 UUID 덕분에 표지 교체 직후에도 이전 캐시와 주소가 겹치지 않는다. 즉시 공개를 중단해야 하는 표지는 CDN 캐시 무효화도 검토한다.

코드 롤백과 데이터 복구를 분리한다. 기존 표지가 없으면 복사 단계는 건너뛰고 원본·썸네일 한 쌍으로 먼저 검증한다.

1. **대상 확인** — DB가 참조하는 원본과 썸네일 경로를 추출한다. 실제 파일이 있는 Railway Volume, EC2 또는 EFS에서 누락 여부를 대조한다.
2. **복사** — 기존 파일을 유지하면서 `/data/covers/{uuid}/...`를 `s3://<표지버킷>/covers/{uuid}/...`로 복사한다. 경로와 파일 크기를 비교하고 표본 이미지를 직접 열어 본다.
3. **전환** — 표지 등록·교체·삭제를 잠시 중지하고 변경분을 반영한다. 모든 서버의 저장소 설정을 바꾼 뒤 기존 표지를 조회하고 테스트 표지를 저장한다. 검증 후 쓰기를 재개한다.
4. **복구** — CDN 오류만 있으면 기존 조회 경로로 되돌린다. 저장소까지 복구해야 하면 쓰기를 중지하고 현재 DB가 참조하는 S3 신규 파일을 기존 폴더에 복사·검증한 뒤 파일 방식으로 복귀한다. 검증 기간에는 원본 저장소를 보존한다.

### 공개 이미지 전송 최적화

![표지 조회 · S3와 선택 사항인 CloudFront](../assets/architecture/cover-delivery.png)

[원본 크기로 보기](../assets/architecture/cover-delivery.png) · [구성도 목록](#구성도-바로가기)

<details>
<summary>Mermaid 구성도 펼치기 · S3와 선택 사항인 CloudFront</summary>

```mermaid
flowchart TD
    U["브라우저"] -->|기본 조회| ALB["ALB"]
    ALB --> APP["EC2 · Nginx와 Spring Boot"]
    APP -->|GetObject| S3[("비공개 표지 버킷")]
    U -.->|선택 · 공개 표지| CF["CloudFront"]
    CF -->|캐시 적중| RESP["캐시에서 응답"]
    CF -->|캐시 미스 · OAC| S3
```

</details>

기본 경로에서는 이미지 전송이 계속 EC2를 거친다. 공개 표지 URL을 CDN으로 변경한 뒤에만 해당 요청이 EC2를 우회한다. OAC는 CloudFront가 S3에 접근하는 권한을 제어한다. 비공개 작품은 앱에서 열람 권한을 검사하고 공개 캐시 경로와 분리한다.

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

## 3. 3일차 고가용성과 자동 확장

![3일차 · 가용 영역 분산과 서버 자동 확장](../assets/architecture/day-3-auto-scaling.png)

[원본 크기로 보기](../assets/architecture/day-3-auto-scaling.png) · [구성도 목록](#구성도-바로가기)

<details>
<summary>Mermaid 구성도 펼치기 · 가용 영역 분산과 서버 자동 확장</summary>

```mermaid
flowchart TD
    accTitle: 3일차 두 가용 영역과 자동 확장
    accDescr: 로드 밸런서가 두 가용 영역의 인스턴스에 요청을 분산한다. 기본 EC2 두 대와 확장 인스턴스는 RDS와 표지용 S3를 공유한다.
    U["사용자"] --> ALB
    subgraph VPC["AWS VPC"]
        ALB["Application Load Balancer"] --> TG["대상 그룹 · 상태 검사"]
        subgraph ASG["Auto Scaling 그룹 · 최소 2대 / 최대 4대"]
            subgraph AZ1["가용 영역 A"]
                EC1["EC2 1 · Nginx + React + Spring Boot"]
            end
            subgraph AZ2["가용 영역 B"]
                EC2["EC2 2 · Nginx + React + Spring Boot"]
            end
            EXTRA["추가 EC2 · 부하 증가 시"]
        end
        TG --> EC1
        TG --> EC2
        TG -.->|확장 시 요청 분산| EXTRA
        EC1 --> DB[("RDS PostgreSQL")]
        EC2 --> DB

        EXTRA -.->|확장 시 DB 연결| DB

    end
    EC1 --> FILE[("S3 · 표지 전용")]
    EC2 --> FILE
    EXTRA -.->|같은 역할과 버킷| FILE
    LT["시작 템플릿"] --> ASG
    CD["CodeDeploy 배포 그룹"] -->|배포 대상| ASG
    CD -.->|순차 배포 시 요청 제어| TG
    CW["CloudWatch · 평균 CPU"] -->|목표 추적 정책| ASG
    class ALB,TG,LT,CD aws
    class EC1,EC2,EXTRA app
    class DB,FILE data
    class CW monitor
    classDef app fill:#DBEAFE,stroke:#2563EB,color:#172554
    classDef aws fill:#FFEDD5,stroke:#EA580C,color:#7C2D12
    classDef data fill:#DCFCE7,stroke:#16A34A,color:#14532D
    classDef monitor fill:#F3E8FF,stroke:#9333EA,color:#581C87
```

</details>

**목표**는 두 가용 영역에 요청을 분산하고 부하에 맞춰 서버 수를 조정하는 것이다. CodeDeploy 배포 대상을 개별 EC2 태그에서 Auto Scaling 그룹으로 전환한다.

### 콘솔에서 따라 하기

1. **EC2 → 시작 템플릿** → 2일차의 AMI, IAM 인스턴스 프로파일, EC2 보안 그룹, User Data를 반영한다. 수동으로 설치했던 항목도 새 서버에서 자동으로 재현돼야 한다.
2. **EC2 → 대상 그룹** → 인스턴스 유형과 HTTP 80, ALB·EC2가 속한 VPC를 선택한다. 상태 검사 경로는 `/api/actuator/health`를 권장한다. 인스턴스에서 먼저 JSON 응답을 확인하고 대상 그룹에서 등록 수와 Healthy 상태를 확인한다.
3. **로드 밸런서 생성 → Application Load Balancer** → 인터넷 경계형, 서로 다른 두 가용 영역의 퍼블릭 서브넷, ALB 보안 그룹을 선택한다. 리스너의 전달 대상을 방금 만든 대상 그룹으로 지정한다.
4. **Auto Scaling 그룹 생성** → 시작 템플릿과 두 AZ의 서브넷을 고르고 기존 대상 그룹을 연결한다. 최소 2, 희망 2, 최대 4로 시작한다. 앱 장애도 교체 기준에 넣으려면 ELB 상태 검사를 켠다. 유예 시간은 서버 설치·배포 시간을 측정해 정한다.
5. **CodeDeploy → 배포 그룹 편집** → 기존 단일 EC2 태그 조건을 제거하고 ASG를 선택한다. 로드 밸런싱을 켜고 같은 대상 그룹을 연결한다. `CodeDeployDefault.OneAtATime`을 지정하고 재배포한다. 앱이 없는 새 서버가 반복 교체되지 않도록 최초 배포와 상태 검사 활성화 시점을 조율한다.
6. **ASG → 자동 크기 조정** → 대상 추적 정책에서 평균 CPU 사용률 50%를 설정한다. 인스턴스 초기화 시간도 반영한다. 2일차 단독 EC2가 대상 그룹에 남지 않았는지 확인한다.

**관찰 순서**  ALB DNS로 요청 → 대상 2개 Healthy 확인 → 승인된 실습 서버에 한정해 부하 적용 → 그룹 평균 CPU와 활동 기록 확인 → 부하 제거 → 축소 확인. 50%는 목표 평균이며 순간적으로 넘는다고 바로 4대가 되지는 않는다.

| 항목 | 설정 |
|---|---|
| 최소 / 희망 / 최대 인스턴스 | 2대 / 2대 / 4대 |
| 그룹 평균 CPU 목표 | 50% |
| 가용 영역 | 2개 이상 |
| 배포 방식 | `OneAtATime` 순차 배포 권장 |
| 장애 복구 | Auto Healing |

### 공유 DB와 이미지 저장소가 필요한 이유

EC2 A에서 등록한 작품을 EC2 B에서 열 수 있어야 한다. PostgreSQL에서 작품·세션·경로를 읽고 표지용 S3에서 같은 키의 이미지 두 개를 읽는다. 모든 인스턴스가 같은 버킷과 리전, 역할 정책을 사용하도록 시작 템플릿도 갱신한다.

### 완료 기준

- 대상 2대가 `Healthy` 상태다.
- 실습 환경에서 부하를 주고 제거하면 서버 수가 늘었다가 줄어든다.
- 순차 배포 중 ALB로 요청을 보내 오류 수와 로그인·표지 유지 여부를 기록한다.

### 차별화 미션 제안

테스트 화면에 응답 서버 별칭과 배포 버전을 표시해 요청 분산과 순차 교체 과정을 전후 비교한다.

## 4. 4일차 운영 자동화와 장애 대응

![4일차 · 승인 · 롤백 · 서버 교체](../assets/architecture/day-4-operations-and-recovery.png)

[원본 크기로 보기](../assets/architecture/day-4-operations-and-recovery.png) · [구성도 목록](#구성도-바로가기)

<details>
<summary>Mermaid 구성도 펼치기 · 승인 · 롤백 · 서버 교체</summary>

```mermaid
flowchart TD
    accTitle: 4일차 승인과 장애 복구 흐름
    accDescr: 빌드 실패는 파이프라인을 중단하고, 승인 거부는 현재 버전을 유지한다. 배포 실패는 롤백하고, 인스턴스 장애는 대체 EC2를 생성한다.
    GH["GitHub Push"] --> SRC["Source"] --> BUILD["CodeBuild"]
    BUILD --> TEST{"빌드 성공?"}
    TEST -->|실패| FAIL["배포 중단 및 로그 분석"]
    TEST -->|성공| AP["Manual Approval"]
    AP -->|승인 알림| SNS["Amazon SNS · 이메일"]
    SNS --> CHECK{"운영자가 콘솔에서 승인?"}
    CHECK -->|거부| STOP["기존 버전 유지"]
    CHECK -->|승인| CD["CodeDeploy"]
    CD --> RESULT{"배포 성공?"}
    RESULT -->|실패| ROLL["자동 롤백"]
    RESULT -->|성공| ASG["Auto Scaling 그룹"]
    ROLL -->|이전 정상 버전| ASG
    ASG --> HEALTH{"인스턴스 정상?"}
    HEALTH -->|정상| SERVICE["서비스 운영"]
    HEALTH -->|장애| HEAL["Auto Healing"]
    HEAL -->|대체 EC2 생성| ASG
    class SRC,BUILD,CD,ASG aws
    class SERVICE,HEAL data
    class FAIL,ROLL,STOP bad
    class AP,SNS monitor
    classDef aws fill:#FFEDD5,stroke:#EA580C,color:#7C2D12
    classDef data fill:#DCFCE7,stroke:#16A34A,color:#14532D
    classDef monitor fill:#F3E8FF,stroke:#9333EA,color:#581C87
    classDef bad fill:#FEE2E2,stroke:#DC2626,color:#7F1D1D
```

</details>

**목표**는 운영자가 승인한 버전만 배포하고 빌드 실패, 배포 실패, 인스턴스 장애를 각각 복구하는 것이다.

### 콘솔에서 따라 하기

1. **SNS → 주제 생성** → 파이프라인과 같은 리전에 표준 주제를 만든다. 이메일 구독을 만들고 메일의 확인 링크를 눌러 구독 상태를 확인한다.
2. **CodePipeline → 편집** → Build와 Deploy 사이에 수동 승인 작업을 넣는다. SNS 주제를 선택하고 파이프라인 역할의 발행 권한과 운영자의 승인 권한을 확인한다.
3. **CodeDeploy → 배포 그룹** → 배포 실패 시 자동 롤백을 켠다. 먼저 정상 버전 A를 성공적으로 배포해 복귀할 기준을 확보한다.
4. **승인 시연** → 버전 B를 거부하고 A가 유지되는지 확인한다. 새 실행을 승인해 B를 배포한다. 메일은 알림이며 승인이나 거부는 콘솔에서 처리한다.
5. **장애 실습** → 팀 실습 환경에서 한 번에 한 가지 장애만 재현한다. 테스트 실패, 배포 검증 실패, 인스턴스 한 대 종료 순으로 진행한다. 매번 정상 상태로 복구한 뒤 다음 실습을 시작한다.

**롤백 주의**  `OneAtATime`에서 마지막 한 대만 실패하면 전체 배포가 성공으로 끝날 수 있다. 롤백 시연은 첫 대상의 검증 실패로 전체 배포 실패를 확인한다. 코드 롤백은 DB 변경이나 삭제된 파일을 되돌리지 않는다.

### 완료 기준

| 검증 시나리오 | 기대 결과 |
|---|---|
| SNS 이메일 구독 후 승인 거부 | Deploy 단계가 실행되지 않고 기존 버전 유지 |
| 다음 실행에서 승인 | 새 버전 배포 |
| 테스트 실패 | CodeBuild에서 중단되고 기존 서비스 유지 |
| 자동 롤백을 켠 뒤 배포 검증 실패 | 직전 성공 버전으로 복귀 |
| 희망 용량을 유지한 채 EC2 한 대 종료 | ASG가 대체 서버를 생성하고 대상 그룹이 Healthy 상태로 복귀 |

## 5. 최종 AWS 아키텍처

사용자는 ALB 주소 하나로 접속한다. CodeDeploy는 승인된 버전을 Auto Scaling 그룹(ASG)의 EC2에 순차 배포한다.

### 사용자 요청과 공유 저장소

![최종 구성 1 · 작품과 AI 표지의 저장 경로](../assets/architecture/final-user-requests-and-storage.png)

[원본 크기로 보기](../assets/architecture/final-user-requests-and-storage.png) · [구성도 목록](#구성도-바로가기)

<details>
<summary>Mermaid 구성도 펼치기 · 작품과 AI 표지의 저장 경로</summary>

```mermaid
flowchart TD
    accTitle: 최종 서비스 구성과 사용자 요청 경로
    accDescr: 브라우저가 ALB로 들어오면 Nginx가 React 화면과 Spring Boot API 요청을 분기한다. 각 백엔드는 공유 저장소와 OpenAI API에 연결된다.
    USER["사용자 브라우저"] --> ALB
    subgraph VPC["AWS VPC"]
        ALB["Application Load Balancer"] --> TG["대상 그룹 · 상태 검사"]
        subgraph ASG["Auto Scaling 그룹 · 2~4대"]
            subgraph AZ1["가용 영역 A · EC2 1"]
                NG1["Nginx · 80"] -->|화면| FE1["React"]
                NG1 -->|/api/| BE1["Spring Boot · 8080"]
            end
            subgraph AZ2["가용 영역 B · EC2 2"]
                NG2["Nginx · 80"] -->|화면| FE2["React"]
                NG2 -->|/api/| BE2["Spring Boot · 8080"]
            end
        end
        TG --> NG1
        TG --> NG2
        subgraph DATA["공유 데이터베이스"]
            DB[("RDS PostgreSQL · 회원, 작품, 좋아요, 세션")]

        end
        BE1 --> DB
        BE2 --> DB

    end
    BE1 -->|표지 저장과 조회| IMG[("S3 · 표지 전용")]
    BE2 -->|표지 저장과 조회| IMG
    BE1 -->|AI 요청| AI["OpenAI API"]
    BE2 -->|AI 요청| AI
    class ALB,TG,NG1,NG2 aws
    class FE1,FE2,BE1,BE2,AI app
    class DB,IMG data
    classDef app fill:#DBEAFE,stroke:#2563EB,color:#172554
    classDef aws fill:#FFEDD5,stroke:#EA580C,color:#7C2D12
    classDef data fill:#DCFCE7,stroke:#16A34A,color:#14532D
```

</details>

브라우저 → ALB → 대상 그룹 → EC2의 Nginx 순서로 요청이 전달된다. Nginx는 React 화면을 제공하고 `/api/` 요청은 Spring Boot로 전달한다.

**따라 읽기**　생성한 표지는 먼저 미리보기로 보여 준다. 사용자가 저장하면 앱이 표지용 S3에 원본과 썸네일을 올리고 RDS에 두 상대 경로를 기록한다. 목록은 썸네일을, 상세 화면은 원본을 요청한다. EC2 이중화와 DB·객체 복구 계획은 별도로 검증한다.

### 빌드, 승인, 배포

![최종 구성 2 · 승인과 순차 배포](../assets/architecture/final-build-approval-and-deployment.png)

[원본 크기로 보기](../assets/architecture/final-build-approval-and-deployment.png) · [구성도 목록](#구성도-바로가기)

<details>
<summary>Mermaid 구성도 펼치기 · 승인과 순차 배포</summary>

```mermaid
flowchart TD
    accTitle: 최종 빌드, 승인, 순차 배포
    accDescr: CodeBuild가 아티팩트를 S3에 저장한다. 운영자가 승인하면 CodeDeploy가 기존 EC2를 순차 배포한다.
    DEV["개발자"] -->|Push| GH["GitHub"]
    GH --> SRC
    subgraph CICD["AWS CodePipeline"]
        SRC["Source · CodeConnections"] --> CB["CodeBuild · React 빌드, Gradle 테스트·bootJar"]
        CB --> AP["Manual Approval"]
        AP -->|승인| CD["CodeDeploy · 순차 배포 및 자동 롤백"]
    end
    CB --> S3[("S3 아티팩트 버킷")]
    S3 -->|배포 파일 다운로드| AG["EC2의 CodeDeploy Agent"]
    CD -.->|배포 지시| AG
    AP -->|승인 요청| SNS["Amazon SNS"]
    SNS -->|이메일| ADMIN["운영자"]
    ADMIN -->|승인 또는 거부| AP
    CD -->|자동 배포| ASG["Auto Scaling 그룹"]
    class SRC,CB,CD,ASG aws
    class S3 data
    class AP,SNS monitor
    classDef aws fill:#FFEDD5,stroke:#EA580C,color:#7C2D12
    classDef data fill:#DCFCE7,stroke:#16A34A,color:#14532D
    classDef monitor fill:#F3E8FF,stroke:#9333EA,color:#581C87
```

</details>

빌드 결과는 배포용 S3에 보관한다. 승인 후 CodeDeploy가 배포를 지시하면 EC2의 Agent가 파일을 내려받는다. 자동 롤백을 활성화하고 이전 성공 리비전을 확보해야 실패 시 복귀할 수 있다.

**따라 읽기**  GitHub가 바뀌면 CodeBuild가 파일을 만들고, 승인이 끝나면 CodeDeploy가 배포를 지시한다. EC2의 Agent가 S3에서 파일을 내려받는다. 한 서버를 대상 그룹에서 빼고 검증 후 복귀시키는 동안 다른 서버가 요청을 받는다.

### 자동 확장과 모니터링

![최종 구성 3 · CPU 목표 추적과 장애 알림](../assets/architecture/final-scaling-and-monitoring.png)

[원본 크기로 보기](../assets/architecture/final-scaling-and-monitoring.png) · [구성도 목록](#구성도-바로가기)

<details>
<summary>Mermaid 구성도 펼치기 · CPU 목표 추적과 장애 알림</summary>

```mermaid
flowchart TD
    accTitle: 최종 자동 확장과 운영 모니터링
    accDescr: CloudWatch의 평균 CPU 사용률에 따라 EC2를 2대에서 4대까지 확장한다. 로그 수집, 대시보드, 장애 알림은 도전 과제다.
    LT["시작 템플릿 · User Data"] --> ASG["Auto Scaling 그룹 · 2~4대"]
    ASG -->|CPU 지표| CW["CloudWatch"]
    CW -->|평균 CPU 목표 50%| ASG
    AG["EC2의 CloudWatch Agent"] -.->|로그 수집 · 도전| CW
    CW -.->|지표 시각화 · 도전| DASH["대시보드"]
    CW -.->|장애 알림 · 도전| SNS["Amazon SNS"]
    SNS -->|이메일| ADMIN["운영자"]
    class LT,ASG aws
    class CW,DASH,SNS monitor
    classDef aws fill:#FFEDD5,stroke:#EA580C,color:#7C2D12
    classDef monitor fill:#F3E8FF,stroke:#9333EA,color:#581C87
```

</details>

ASG는 시작 템플릿으로 EC2를 생성하고, CloudWatch의 평균 CPU 지표를 기준으로 2~4대를 운영한다. 목표 CPU 사용률은 50%다.

**따라 읽기**  CPU 기본 지표는 목표 추적에 쓴다. 선택 과제에서는 각 EC2에 CloudWatch Agent를 설치해 앱·Nginx·배포 로그를 수집한다. 로그를 경보에 사용하려면 지표 필터 등으로 지표를 만든다. 대시보드에서 CPU와 정상 대상 수를 함께 본다.

## 6. 일차별 구축 범위

각 열은 해당 일차까지 누적된 구성이다. **필수**는 교안 기본 미션, **권장**은 작가의 산책에 맞춘 추가 설계, **도전**은 선택 과제를 뜻한다.

| 구성 요소 | 1일차 | 2일차 | 3일차 | 4일차 |
|---|:---:|:---:|:---:|:---:|
| GitHub | 필수 | 필수 | 필수 | 필수 |
| CodePipeline | 필수 | 필수 | 필수 | 필수 |
| CodeBuild | 필수 | 필수 | 필수 | 필수 |
| S3 아티팩트 | 필수 | 필수 | 필수 | 필수 |
| CodeDeploy | — | 필수 | 필수 | 필수 |
| EC2 | — | 필수 | 필수 | 필수 |
| Nginx | — | 필수 | 필수 | 필수 |
| RDS PostgreSQL | — | 권장 | 권장 | 권장 |
| 표지용 S3와 EC2 역할 | — | 구현·단일 서버 검증 | 공유 검증 | 복구 검증 |
| CloudFront와 OAC | — | — | 선택 | 선택 |
| ALB 및 대상 그룹 | — | — | 필수 | 필수 |
| Auto Scaling | — | — | 필수 | 필수 |
| 시작 템플릿 | — | — | 필수 | 필수 |
| CloudWatch 로그·대시보드·경보 | — | — | 도전 | 도전 |
| SNS 승인 알림 | — | — | — | 필수 |
| Manual Approval | — | — | — | 필수 |
| 자동 롤백 검증 | — | — | — | 필수 |
| Auto Healing 검증 | — | — | — | 필수 |

RDS·표지용 S3는 팀의 확장 설계다. 권한과 예산을 먼저 확인한다. DB와 이미지가 로컬에만 있는 상태에서는 다중 서버 데이터 공유를 완료로 기록하지 않는다. CloudWatch 로그·경보, CloudFront, EKS는 기본 배포와 구분해 평가한다.

## 7. 팀 검증 기록

각 담당자는 실제 결과와 캡처 위치를 기록한다. 캡처 전에는 계정 정보, 토큰과 키를 가린다.

| 일차 | 시연할 내용 | 남길 증거 | 결과 / 담당 |
|---|---|---|---|
| 1 | 커밋 한 번으로 테스트와 빌드 | 커밋 ID, 성공 로그, 산출물 목록 | 미검증 |
| 2 | 화면 문구 변경, 로그인, 표지 저장 | 배포 이벤트와 변경 전후 화면 | 미검증 |
| 3 | 부하 증가·제거, 순차 배포 중 요청 | CPU 그래프, 서버 수 변화, 오류 수 | 미검증 |
| 3 · 차별화 | 서버 별칭과 버전 표시 전후 비교 | 같은 회원이 다른 서버에서 같은 표지를 보는 화면 | 미검증 |
| 4 | 거부·승인, 빌드 실패, 롤백, 서버 교체 | 실행 ID, 복귀 버전, Healthy 복구 시간 | 미검증 |

### 문제가 생기면 어디부터 볼까?

| 증상 | 처음 확인할 곳 | 확인할 내용 |
|---|---|---|
| GitHub 변경이 반영되지 않음 | CodePipeline의 Source | 실제 커밋 브랜치, 연결 상태, 변경 감지 |
| 배포 파일을 찾지 못함 | S3 아티팩트와 CodeDeploy 이벤트 | 최상위 appspec.yml, 스크립트 경로, EC2 읽기 권한 |
| 특정 팀원만 EC2에 접속 가능 | 실제 접속 주소와 EC2 보안 그룹 | 팀원 공인 IP 허용 범위와 HTTP·HTTPS 구분, ALB 전환 시 공유 주소 확인 |
| ALB에서 503 | EC2 → 대상 그룹 → 대상 | 등록 수, 상태 사유, 포트, 보안 그룹 |
| Nginx에서 502 | EC2 내부 Spring Boot | 앱 기동 로그, DB 스키마, 8080 응답 |
| 작품 API가 HTML 반환 | Nginx 설정과 브라우저 네트워크 탭 | /api/ 프록시, 접두사 제거, 실제 요청 URL |
| 표지 생성 504 또는 저장 413 | ALB와 Nginx 로그 | 504는 대기 시간, 413은 요청 크기부터 확인 |
| 서버가 바뀔 때만 표지가 사라짐 | 두 EC2의 저장 방식과 DB 연결 | 로컬 폴더 사용 여부, 같은 버킷·리전·객체 키 확인 |
| 표지 저장 또는 조회 시 403 | EC2 인스턴스 역할, 버킷 정책 | covers/* 권한, 요청 주체, OAC 설정 확인 |
| 표지 조회 시 404 | DB 상대 경로와 실제 객체 키 | /api 접두사 제거, UUID와 두 파일명 대조 |
| ValidateService 실패 | 해당 인스턴스의 배포 훅과 Nginx 로그 | 8080 직접 응답과 80 프록시 응답 비교 |

**실습 종료**  발표와 증빙이 끝나면 팀 담당자가 교육 환경의 정리 지침과 보관할 데이터를 확인한다. ASG가 남아 있으면 EC2만 종료해도 다시 생성될 수 있다. ALB, RDS, S3, NAT, IP, 스냅샷 등 남은 유료 리소스와 소유자를 함께 확인한다.

## 참고 자료

- 6차 교안 19~22쪽, 39~41쪽과 일차별 과제 수행 가이드
- [5차 프론트 요청 코드](https://github.com/aivle-apple/author-walk/blob/dev/frontend/src/features/books/api/booksApi.js) · [Spring Boot 설정](https://github.com/aivle-apple/author-walk/blob/dev/backend/src/main/resources/application.yaml)
- [AWS 아키텍처 아이콘](https://aws.amazon.com/architecture/icons/) · [AWS Labs 아이콘 리소스](https://github.com/awslabs/aws-icons-for-plantuml)
- [Nginx 프록시 설정](https://nginx.org/en/docs/http/ngx_http_proxy_module.html) · [요청 본문 제한](https://nginx.org/en/docs/http/ngx_http_core_module.html#client_max_body_size)
- [CodeDeploy와 로드 밸런서](https://docs.aws.amazon.com/codedeploy/latest/userguide/integrations-aws-elastic-load-balancing.html)
- [ASG 상태 검사](https://docs.aws.amazon.com/autoscaling/ec2/userguide/health-checks-overview.html)
- [EC2 배포 준비](https://docs.aws.amazon.com/codedeploy/latest/userguide/instances-ec2-configure.html)
- [수동 승인](https://docs.aws.amazon.com/codepipeline/latest/userguide/approvals.html)
- [ALB 유휴 시간](https://docs.aws.amazon.com/elasticloadbalancing/latest/application/edit-load-balancer-attributes.html)
- [AWS의 EFS와 S3 비교](https://aws.amazon.com/compare/efs-and-s3/)
- [CloudFront의 콘텐츠 전송 방식](https://docs.aws.amazon.com/AmazonCloudFront/latest/DeveloperGuide/HowCloudFrontWorks.html)
- [CloudFront에서만 S3 원본에 접근하도록 설정하는 방법](https://docs.aws.amazon.com/AmazonCloudFront/latest/DeveloperGuide/private-content-restricting-access-to-s3.html)
- [순차 배포와 실패 판정](https://docs.aws.amazon.com/codedeploy/latest/userguide/deployment-configurations.html)
- [GitHub 연결](https://docs.aws.amazon.com/codepipeline/latest/userguide/action-reference-CodestarConnectionSource.html)