# 인증·권한 사용법

> #13(로그인)·#32(Security 적용) 이후 기준. 팀원 할 일은 [security-migration.md](security-migration.md)

## 1. 컨트롤러에서 현재 사용자 받기

```java
@GetMapping
public ApiResponse<OrderListResponse> getOrders(@AuthenticationPrincipal LoginUser user) {
    return ApiResponse.ok(orderService.getOrders(user.id()));
}
```

- `LoginUser(Long id, Role role)`: `id`는 역할에 따라 `user_id` 또는 `owner_id`
- 고객·업주 테이블의 id가 겹치므로(고객 3번 ≠ 업주 3번) **id는 항상 역할과 함께** 본다
- 사용자 id를 주소·쿼리·본문·헤더로 직접 받지 않는다
- 역할 검사(`if (!user.isOwner())`)는 컨트롤러에서 하지 않는다. 아래 3번 URL 규칙이 먼저 막는다

## 2. 로그인 흐름 (쿠키)

| 메서드 | 주소 (고객 `/api/customer/auth`, 업주 `/api/owner/auth`) | 설명                                                             |
| ------ | -------------------------------------------------------- | ---------------------------------------------------------------- |
| POST   | `/signup`                                                | 가입 (201)                                                       |
| POST   | `/login`                                                 | 로그인 → 토큰 쿠키 2개 발급, 본문은 `{ userId }` / `{ ownerId }` |
| POST   | `/refresh`                                               | 리프레시 쿠키로 새 쿠키 2개 (쓴 리프레시는 다시 못 씀)           |
| POST   | `/logout`                                                | 리프레시 폐기 + 쿠키 삭제 (항상 200)                             |
| GET    | `/me`                                                    | 내 정보 (로그인 필요)                                            |

| 쿠키            | 수명                | 경로                                                     |
| --------------- | ------------------- | -------------------------------------------------------- |
| `access_token`  | 30분                | `/` (모든 API)                                           |
| `refresh_token` | 고객 14일, 업주 7일 | `/api/{customer\|owner}/auth` (재발급·로그아웃에만 실림) |

- 모두 HttpOnly(JS로 못 읽음), SameSite=Strict. 토큰을 JS로 읽거나 저장하지 않는다
- 프론트 요청에는 쿠키를 실어야 한다: fetch `credentials: 'include'`, axios `withCredentials: true`, SSE `new EventSource(url, { withCredentials: true })`
- 고객 토큰과 업주 토큰은 서명 키가 달라 서로의 서버에서 쓸 수 없다

## 3. URL 규칙 (위에서 처음 맞는 줄이 적용)

| 주소                                                                  | 누가                                                            |
| --------------------------------------------------------------------- | --------------------------------------------------------------- |
| `/api/{customer\|owner}/auth/signup`, `/login`, `/refresh`, `/logout` | 누구나                                                          |
| `GET /api/customer/stores/**`, `GET /api/customer/categories/**`      | 누구나 (가게 목록·상세·메뉴판·가게 리뷰·카테고리)               |
| `/api/customer/**` 나머지                                             | 고객 로그인                                                     |
| `/api/owner/**`                                                       | 업주 로그인                                                     |
| `/api/**` 나머지                                                      | 로그인                                                          |
| `/internal/**`                                                        | 다른 서버만 (공유 키, [internal-events.md](internal-events.md)) |

새 공개 주소가 필요하면 `common` `SecurityConfig`에 추가한다 (인증 담당에게 먼저 알리기).

## 4. 실패 응답

| 상황                             | 상태 | `error.code`           | 프론트가 할 일                         |
| -------------------------------- | ---- | ---------------------- | -------------------------------------- |
| 로그인 안 함                     | 401  | `COMMON_UNAUTHORIZED`  | 로그인 화면                            |
| 액세스 만료 (30분)               | 401  | `AUTH_TOKEN_EXPIRED`   | `/auth/refresh` 호출 후 원래 요청 다시 |
| 위조·다른 서버 토큰              | 401  | `AUTH_TOKEN_INVALID`   | 로그인 화면                            |
| 재발급 실패                      | 401  | `AUTH_REFRESH_INVALID` | 로그인 화면                            |
| 역할 불일치 (고객 → 업주 API 등) | 403  | `COMMON_FORBIDDEN`     | 접근 불가 안내                         |

## 5. 남의 데이터 확인 (서비스에서)

URL 규칙은 "업주냐"까지만 본다. **"내 것이냐"는 서비스에서** 확인한다.

**고객**: 조회 조건에 사용자 id를 같이 넣는다 → 남의 것은 없는 것처럼 404

```java
OrderEntity order = orderRepository.findByIdAndUserId(orderId, userId)
        .orElseThrow(() -> new BusinessException(OrderErrorCode.ORDER_NOT_FOUND));
```

**업주**: `StoreOwnershipChecker`를 쓴다 (owner-server `service/store`)

| 메서드                           | 언제                                                       |
| -------------------------------- | ---------------------------------------------------------- |
| `findMyStore(ownerId, storeId)`  | 가게 번호로 들어온 요청. 가게를 돌려준다                   |
| `checkMyStore(ownerId, storeId)` | 확인만 필요할 때                                           |
| `requireMine(store, ownerId)`    | 메뉴·리뷰처럼 다른 엔티티에서 꺼낸 가게                    |
| `isMine(store, ownerId)`         | 자기 에러 코드를 쓰고 싶을 때 (예: 주문 `ORDER_NOT_OWNER`) |

- 없는 가게 404 `STORE_NOT_FOUND`, 남의 가게 403 `STORE_NOT_OWNER`
- 주인 없는 수집 가게는 누구의 가게도 아니다

```java
public List<MenuResponse> findMenus(Long ownerId, Long storeId) {
    StoreEntity store = storeOwnershipChecker.findMyStore(ownerId, storeId);
    ...
}
```

## 6. 로컬 개발: 테스트 헤더

Talend·Postman으로 확인할 때 로그인 없이 헤더로 사용자를 정할 수 있다. **기본은 꺼져 있다.**

- 켜기: `.env`에 `DEV_HEADER_ENABLED=true` (고객·업주 서버)
- **배포에서는 절대 켜지 않는다** (헤더 하나로 남의 계정 행세 가능)
- 켜도 쿠키 로그인이 있으면 쿠키가 우선

| 헤더             | 값                   | 없으면                 |
| ---------------- | -------------------- | ---------------------- |
| `X-Test-User-Id` | 1 이상의 숫자        | 둘 다 없으면 고객 1번  |
| `X-Test-Role`    | `CUSTOMER` / `OWNER` | id만 있으면 `CUSTOMER` |

```bash
curl http://localhost:8082/api/owner/stores -H "X-Test-User-Id: 3" -H "X-Test-Role: OWNER"
```

## 7. 테스트에서

- 서비스 테스트: 사용자 id를 그냥 넘긴다
- 컨트롤러 테스트(`@WebMvcTest`)에서 권한까지 확인: `@Import(SecurityConfig.class)` + `properties = "ddip.auth.dev-header.enabled=true"` + 헤더로 역할 지정
  - 역할이 안 맞으면 403 `COMMON_FORBIDDEN` (시큐리티가 컨트롤러보다 먼저 막음)
- 인증과 상관없는 컨트롤러 테스트는 `@AutoConfigureMockMvc(addFilters = false)`로 필터를 끈다
