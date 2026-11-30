# 시큐리티 도입 이후 해야 할 것

> #32(Security 적용) 머지 후 팀원별 할 일. Sprint 2 안에 끝내는 것이 목표
> 사용법은 [auth.md](auth.md), 자세한 배경은 Confluence 작업 기록 「#32 1~4차」

## 1. 무엇이 바뀌었나

| 전 | 후 |
| --- | --- |
| 모든 API가 열려 있음 | 공개 주소 외에는 로그인 필요, 역할(고객/업주)별로 막힘 |
| 헤더 `X-Test-User-Id`로 사용자 지정 | 로그인 쿠키로 사용자 지정. 헤더는 기본 꺼짐(로컬에서만 `.env`로 켬) |
| 업주 역할 검사를 컨트롤러에서 직접 | 시큐리티가 컨트롤러보다 먼저 막음 → 403 `COMMON_FORBIDDEN` |
| "내 가게" 확인이 서비스마다 복사, 에러 코드 제각각 | `StoreOwnershipChecker` 하나로 (404 `STORE_NOT_FOUND`, 403 `STORE_NOT_OWNER`) |
| CORS는 고객 서버 `WebConfig` | `common` `SecurityConfig` (쿠키 전송 허용) |

## 2. 안 하면 깨지는 것 (프론트·연동)

### 고객 앱 (Flutter) — 현우·지환

| 할 일 | 방법 |
| --- | --- |
| 로그인 쿠키 실어 보내기 | 웹(크롬): 요청에 `withCredentials` / 모바일: 쿠키 저장·전송 (cookie jar) |
| 401 처리 | `AUTH_TOKEN_EXPIRED` → `POST /api/customer/auth/refresh` → 원래 요청 다시 / `AUTH_REFRESH_INVALID`·`AUTH_TOKEN_INVALID`·`COMMON_UNAUTHORIZED` → 로그인 화면 |
| 앱 시작 시 로그인 확인 | `GET /api/customer/auth/me` (401이면 로그인 화면) |
| SSE 주문 추적 | `/api/customer/orders/{orderId}/stream`에 쿠키가 실리게 |
| 로그인 없이 보이는 화면 | 가게 목록·상세·메뉴판·가게 리뷰·카테고리는 로그인 전에도 호출 가능 |

### 업주 웹 (React) — Jin·두현

| 할 일 | 방법 |
| --- | --- |
| 로그인 쿠키 실어 보내기 | fetch `credentials: 'include'` / axios `withCredentials: true` |
| 401 처리 | 고객 앱과 같음 (`/api/owner/auth/refresh`) |
| SSE 실시간 주문 접수 | `new EventSource(url, { withCredentials: true })` |
| 로그인·가입 화면 | 승민 (#74) |

### 로컬에서 API 직접 확인할 때 (전원)

- 방법 1: 로그인 API 호출 → 받은 쿠키로 요청 (Talend·Postman은 쿠키를 자동 저장)
- 방법 2: `.env`에 `DEV_HEADER_ENABLED=true` → 지금처럼 `X-Test-User-Id`, `X-Test-Role` 헤더
- **배포 서버에서는 `DEV_HEADER_ENABLED`를 절대 켜지 않는다**

## 3. 하면 깔끔해지는 것 (백엔드 정리, Sprint 2 스토리)

### 컨트롤러 역할 검사 제거

시큐리티가 먼저 막아서 이제 실행되지 않는 코드다. 지워도 동작은 같다.

| 담당 | 파일 | 지울 것 |
| --- | --- | --- |
| Jin | `StoreController`, `OwnerOrderController`, `ImageController` | `if (!user.isOwner()) throw new BusinessException(OwnerErrorCode.OWNER_ROLE_REQUIRED)` |
| 두현 | `MenuController`, `ReviewController` | 같음 |

- 다 지우면 `OwnerErrorCode.OWNER_ROLE_REQUIRED` 삭제
- 컨트롤러 테스트의 "고객이 부르면 403" 테스트는 남긴다 (시큐리티가 막는지 확인하는 용도, 기대 코드는 이미 `COMMON_FORBIDDEN`)

### "내 가게" 확인을 `StoreOwnershipChecker`로

| 담당 | 지금 있는 곳 | 바꿀 것 |
| --- | --- | --- |
| Jin | `StoreService.findMyStore` / `checkMyStore` | `storeOwnershipChecker.findMyStore` / `checkMyStore` (`OwnerOrderService`·`OwnerOrderHistoryService`가 `storeService.checkMyStore`를 쓰는 곳 포함) |
| Jin | `OwnerOrderChanger.findMyOrder`, `OwnerOrderHistoryService` 주문 상세 | `storeOwnershipChecker.isMine(order.getStore(), ownerId)` + 기존 `ORDER_NOT_OWNER` 유지 |
| 두현 | `MenuService.findMyStore` / `checkOwner` / `findMyMenu` | 가게: `findMyStore`, 메뉴에서 꺼낸 가게: `requireMine(menu.getStore(), ownerId)` |
| 두현 | `ReviewService.findMyStore` / `checkOwner` / `findMyReview` | 같은 방식 |

- 에러 코드가 바뀐다: 메뉴·리뷰의 `COMMON_NOT_FOUND`/`COMMON_FORBIDDEN` + 메시지 → `STORE_NOT_FOUND`/`STORE_NOT_OWNER`. 해당 테스트 기대값도 같이 수정
- 고객 쪽은 이미 `findByIdAndUserId`(남의 것은 404)로 통일돼 있어 바꿀 것 없음

## 4. 배포 전 확인 (승민)

| 항목 | 값 |
| --- | --- |
| `CUSTOMER_JWT_SECRET`, `OWNER_JWT_SECRET` | 환경변수로 각각 다른 무작위 값 (`openssl rand -base64 48`). yml 기본값 사용 금지 |
| `JWT_COOKIE_SECURE` | `true` (HTTPS) |
| `DEV_HEADER_ENABLED` | 넣지 않거나 `false` |
| `ddip.cors.allowed-origin-patterns` | 실제 프론트 주소 |
| 도메인 | 프론트와 API가 같은 뿌리 도메인 (예: `ddip.com` + `api.ddip.com`). 다르면 SameSite=Strict 쿠키가 안 감 |