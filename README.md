# 띱 (DDIP) — Backend

> <!-- TODO: 한 줄 소개 문구 (예: "주문부터 배달 로봇까지, 동네 배달을 한 번에.") -->

위치 기반 **배달 주문·결제·배차 플랫폼**의 백엔드입니다.
고객 앱, 업주 웹, 배달(로봇) 배차, 매장 관리 시스템을 **Spring Boot 멀티 모듈 서버 4개**로 나눠 개발하고 있습니다.

- 기간: 2026.11.25 ~ 진행 중 (Sprint 2)
- 팀: 5명 · [main2-delivery](https://github.com/main2-delivery)
- 스택: Java 17 · Spring Boot 4.1 · JPA · Flyway · MySQL · Redis · SSE · Toss Payments · FCM · Prometheus/Grafana/k6

> 🚧 **개발 진행 중인 저장소입니다.** 화면·시연·성과 수치는 기능이 완성되는 대로 채워 갑니다.

<!-- TODO: 메인 이미지 (docs/images/main.png) — 고객 앱 + 업주 웹 화면을 나란히 -->

## 관련 저장소

| 저장소 | 내용 |
| --- | --- |
| **backend** (여기) | Spring Boot 멀티 모듈 서버 |
| [customer-app](https://github.com/main2-delivery/customer-app) | 고객 앱 · Flutter |
| [owner-web](https://github.com/main2-delivery/owner-web) | 업주 웹 · React / TypeScript |
| [ml-python](https://github.com/main2-delivery/ml-python) | 배달·서비스 ML · FastAPI |

## 진행 상황

### Sprint 1 — 주문이 처음부터 끝까지 흐르게 ✅

| 영역 | 완료한 기능 |
| --- | --- |
| 공통 | 공통 응답·예외 형식, Flyway 스키마 관리, GitHub Actions 빌드 검사, 측정 도구(Prometheus·Grafana·k6) |
| 인증 | 고객·업주 회원가입/로그인, **JWT HttpOnly 쿠키** 발급·재발급(회전)·로그아웃, URL 권한, 가게 소유권 확인 공통 부품 |
| 고객 | 배달 주소(주소→좌표 자동 변환, 현재 위치 찾기), 홈 카테고리, 가게 목록·상세·메뉴판(배달 반경 기준), 장바구니, 찜, 리뷰 |
| 주문 | 주문 생성·금액 검증, 주문 내역·상세·접수 전 취소, **주문 상태 실시간 추적(SSE)** |
| 업주 | 입점 신청·가게 정보 수정, 영업 상태·이미지, 메뉴 CRUD(품절·숨김·대표·복사), 리뷰 답글, **실시간 주문 접수**·접수/거절·조리 완료, 오늘 요약 |
| 서버 간 | 서버 간 주문 이벤트(`OrderEvent`), `/internal/**` 공유 키 인증 |

### Sprint 2 — 결제·배달·매장 관리 🚧

- [x] **토스페이먼츠** 결제 승인·검증·환불, 결제대기 상태, 결제 만료
- [x] 환불 재시도(같은 멱등키, 최대 3회)와 잔액 이중 복구 방지
- [x] **결제 대사** — 7가지 불일치 검사, 우리 DB ↔ 토스 상태·잔액 비교, 매일 새벽 4시 스케줄러
- [x] 늦게 도착한(순서가 바뀐) 주문 이벤트는 DB 상태와 비교해 무시
- [x] 알림센터 API와 **FCM 푸시** 발송
- [x] 접수 시 조리 예상 시간, 가게 소개·알림, 임시 휴무
- [x] 배달 서버 기반 — 로봇·배달 테이블, 배차 대기, 배달 이벤트, 수동 단계 API
- [x] 매장 관리 시스템 — 가입·**매장별 스키마** 생성, 별도 MySQL 분리, 재료 등록·수정·삭제·부족 목록
- [ ] 매장 관리 — 매장별 사용자 정의 항목(custom column)
- [ ] 서버 간 이벤트를 REST → **RabbitMQ**로 전환
- [ ] 배달 로봇 자동 배차 <!-- TODO: 실제 남은 항목 확인 -->
- [ ] k6 부하 테스트 Before/After 측정

## 시스템 구성

<!-- TODO: 시스템 구성도 이미지 (docs/images/architecture.png) -->

```mermaid
flowchart LR
    CA[고객 앱<br/>Flutter] --> CS
    OW[업주 웹<br/>React] --> OS
    OW --> SS

    subgraph backend
        CS[customer-server<br/>:8081]
        OS[owner-server<br/>:8082]
        DS[delivery-server<br/>:8083]
        SS[store-server<br/>:8084]
    end

    CS <-- OrderEvent<br/>/internal/** --> OS
    OS -- OrderEvent --> DS
    CS --> TOSS[Toss Payments]
    CS --> FCM[FCM]

    CS & OS & DS --> DB[(MySQL<br/>ddip)]
    SS --> SDB[(MySQL<br/>ddip_saas + 매장별 스키마)]
    CS & OS --> R[(Redis)]
```

| 모듈 | 역할 | 포트 |
| --- | --- | --- |
| `common` | 공통 응답·예외, 인증 필터, 서버 간 REST 호출, 내부 API 키 필터 | - |
| `core-domain` | 고객·업주·배달 서버가 함께 쓰는 엔티티, Flyway 마이그레이션, `OrderEvent` | - |
| `customer-server` | 고객 API (주소·가게·장바구니·주문·결제·리뷰·알림) | 8081 |
| `owner-server` | 업주 API (입점·가게·메뉴·주문 접수·리뷰 답글·휴무) | 8082 |
| `delivery-server` | 배차·배달 (로봇, 배달 단계) | 8083 |
| `store-server` | 매장 관리 시스템 (매장별 스키마, 재고·재료) | 8084 |

- **배달 앱 DB와 매장 관리 DB를 프로그램 단위로 분리** — `store-server`는 별도 MySQL(`saas-mysql`)만 바라봐 배달 앱 데이터에 닿을 수 없고, 그 안에서 `ddip_store_{storeId}` 스키마로 매장끼리 다시 나눕니다.
- **서버 간 이벤트는 커밋 뒤에만** — 트랜잭션 안에서 `OrderEvent`를 발행하고, 커밋된 뒤에만 다른 서버로 보냅니다. 메시지 모양은 Sprint 2의 MQ 메시지와 같게 맞춰 두었습니다.

## 기술적 고민과 해결

> 진행하면서 채워 갑니다. 아래는 지금까지 다룬 주제입니다.

<!-- TODO: 각 항목을 "문제 / 해결 / 결과" 형식으로 정리. 측정 수치가 생기면 결과에 추가 -->

### 1. 결제와 우리 DB가 어긋나는 문제
- **문제** 결제 승인·환불 도중 장애가 나면 토스와 우리 DB의 결제 상태·금액이 달라질 수 있습니다.
- **해결** 7가지 불일치 유형을 정의해 매일 새벽 4시에 대사하고, 발견부터 해결까지 기록(V9)합니다. 멈춘 환불은 같은 멱등키로 다시 요청하고, 실패한 환불은 3회까지 재시도합니다.

### 2. 순서가 바뀌어 도착한 주문 이벤트
- **문제** 서버 간 이벤트가 늦게 도착하면 이미 지난 상태로 주문을 되돌릴 수 있습니다.
- **해결** 이벤트마다 `eventId`로 중복을 거르고, 현재 DB 상태와 비교해 뒤처진 이벤트는 무시합니다.

### 3. 매장 데이터 격리 (멀티 테넌시)
- **문제** 매장 관리 시스템은 매장마다 자기 데이터만 보여야 하고, 배달 앱 데이터와도 섞이면 안 됩니다.
- **해결** 매장별 스키마 + 커넥션 풀 하나, 요청마다 인터셉터로 매장을 지정합니다. 스키마 변경은 Flyway로 기존 매장 스키마까지 자동 마이그레이션합니다.

## 기술 스택

| 영역 | 사용 기술 |
| --- | --- |
| Backend | Java 17, Spring Boot 4.1, Spring Data JPA, Spring Security, Validation, Gradle 멀티 모듈 |
| DB | MySQL 8.4, Redis 7, Flyway |
| 인증 | JWT (HttpOnly 쿠키, 리프레시 회전) |
| 실시간·알림 | SSE, FCM |
| 결제 | Toss Payments |
| 외부 API | Kakao 로컬(주소 → 좌표) |
| 측정·운영 | Prometheus, Grafana, k6, Docker Compose, GitHub Actions |

## 팀

<!-- TODO: 이름·담당 확인 필요 -->

| 이름 | GitHub | 담당 |
| --- | --- | --- |
| | [@SeungMinShin01](https://github.com/SeungMinShin01) | 프로젝트 구조, 인증·보안, 서버 간 이벤트, 배달 서버 |
| | [@hanwooya361](https://github.com/hanwooya361) | 장바구니·주문·주문 추적(SSE), 결제·환불·대사 |
| 정형진 | [@Hyeongjin3581](https://github.com/Hyeongjin3581) | 입점·가게 정보, 업주 주문 접수, 휴무·공지 |
| | [@Jihwan0209](https://github.com/Jihwan0209) | 주소·가게 목록, 리뷰, 알림센터·FCM |
| 김두현 | [@kimdoodoo12](https://github.com/kimdoodoo12) | 업주 메뉴·리뷰, 매장 관리 시스템(store-server) |

<details>
<summary><b>실행 방법</b></summary>

사전 준비: JDK 17, Docker

```bash
# 1. MySQL(배달 앱 3307 · 매장 관리 3308), Redis, Prometheus, Grafana
docker compose up -d

# 2. 서버 (필요한 것만)
./gradlew :customer-server:bootRun   # 8081
./gradlew :owner-server:bootRun      # 8082
./gradlew :delivery-server:bootRun   # 8083
./gradlew :store-server:bootRun      # 8084
```

접속 정보 기본값은 `docker-compose.yml`과 맞춰져 있어 `.env` 없이도 로컬에서 실행됩니다.
값을 바꾸려면 `.env.example`을 `.env`로 복사해 수정합니다. `.env`는 올리지 않습니다.

- 서버는 `spring.config.import`로 `backend/.env`를 직접 읽습니다 (Spring은 `.env`를 자동으로 읽지 않음).
- 주소 → 좌표 변환은 카카오 REST API 키(`KAKAO_REST_API_KEY`)가 필요합니다. 비어 있어도 서버는 뜨고, 좌표 변환만 400으로 실패합니다.

</details>

<details>
<summary><b>측정 (Before / After)</b></summary>

| 도구 | 주소 | 용도 |
| --- | --- | --- |
| Prometheus | http://localhost:9090 | 서버 4개의 수치를 5초마다 수집. `Status > Targets`에서 `UP` 확인 |
| Grafana | http://localhost:3000 (admin / admin) | 수치를 그래프로 확인. Prometheus는 이미 연결됨 |
| k6 | 명령으로 실행 | 부하를 걸어 응답 시간·실패율 측정 |

```bash
docker compose run --rm k6 run /scripts/smoke.js
```

스크립트는 `k6/`에 두고 `smoke.js`를 복사해 자기 API에 맞게 고쳐 씁니다.
측정 순서: 수정 전 코드로 k6 실행 → 결과·그래프 캡처(Before) → 코드 수정 → 같은 스크립트로 다시 실행 → 캡처(After).
서버는 도커 밖(로컬)에서 실행하고, 도커 안의 도구들이 `host.docker.internal`로 접속합니다.

</details>

<details>
<summary><b>개발 규칙 (폴더 · 브랜치 · 커밋 · 문서)</b></summary>

**폴더** — 계층 먼저, 그 안에서 기능 폴더로 나눕니다. `controller/order`, `service/order`, `repository/order`, `dto/order`. 엔티티는 서버 모듈이 아니라 `core-domain`에 둡니다.

**브랜치** — `main`에는 PR로만 반영합니다. 작업 브랜치는 `feature/번호-설명` 또는 `feature/설명` (예: `feature/33-order-create`).

**커밋 메시지** — `종류: 내용`. Jira 번호는 붙이지 않거나, 붙일 때는 `DUDU-` 없이 번호만 씁니다.
예: `feat: 주문 생성 API (#33)`, `fix: 장바구니 수량 검증`
종류: `feat` 기능 · `fix` 수정 · `refactor` 구조 개선 · `docs` 문서 · `test` 테스트 · `chore` 설정·빌드

**규칙 문서**

| 문서 | 내용 |
| --- | --- |
| [docs/api-response.md](docs/api-response.md) | 응답 모양, 에러 코드 만들기·던지기, 상태 코드 고르는 기준 |
| [docs/auth.md](docs/auth.md) | 로그인 쿠키, URL 규칙, 실패 응답, `StoreOwnershipChecker`, 로컬 테스트 헤더 |
| [docs/security-migration.md](docs/security-migration.md) | 시큐리티 도입 이후 팀원별 할 일 |
| [docs/internal-events.md](docs/internal-events.md) | 서버 간 주문 이벤트(`OrderEvent`), `/internal/**` 공유 키, 새 이벤트 추가 방법 |

</details>
