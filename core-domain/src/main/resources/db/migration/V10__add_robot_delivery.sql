-- V8: 로봇 배달 기반 (DUDU-101)
-- robot    : 배달 로봇. 상태·현재 위치·배터리. version 은 배차 동시성(같은 로봇 두 번 배정 방지, DUDU-37)용 낙관적 락
-- delivery : 주문 1건 = 배달 1건. 조리 완료(ORDER_COOKED) 때 WAITING 으로 생기고 배차·출발·완료 시각을 남김

CREATE TABLE robot (
    robot_id    BIGINT        NOT NULL AUTO_INCREMENT,
    name        VARCHAR(30)   NOT NULL,                       -- 화면 표시용 (띱-01)
    status      VARCHAR(20)   NOT NULL DEFAULT 'IDLE',        -- IDLE / DELIVERING / CHARGING
    lat         DECIMAL(10,7) NOT NULL,                       -- 현재 위치
    lng         DECIMAL(10,7) NOT NULL,
    battery     INT           NOT NULL DEFAULT 100,           -- 0~100 (Sprint 2는 표시만)
    version     BIGINT        NOT NULL DEFAULT 0,
    created_at  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (robot_id),
    UNIQUE KEY uk_robot_name (name),
    KEY idx_robot_status (status)                             -- 대기 로봇 찾기
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

CREATE TABLE delivery (
    delivery_id  BIGINT        NOT NULL AUTO_INCREMENT,
    order_id     BIGINT        NOT NULL,
    robot_id     BIGINT        NULL,                          -- 배차 전에는 NULL
    status       VARCHAR(20)   NOT NULL DEFAULT 'WAITING',    -- WAITING / ASSIGNED / DELIVERING / DELIVERED
    pickup_lat   DECIMAL(10,7) NOT NULL,                      -- 가게 좌표 (생성 시점 복사)
    pickup_lng   DECIMAL(10,7) NOT NULL,
    dropoff_lat  DECIMAL(10,7) NOT NULL,                      -- 배달지 좌표 (주문 시점 값 복사)
    dropoff_lng  DECIMAL(10,7) NOT NULL,
    assigned_at  DATETIME      NULL,                          -- 로봇 배정
    started_at   DATETIME      NULL,                          -- 가게에서 음식 싣고 출발
    completed_at DATETIME      NULL,                          -- 배달 완료
    created_at   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,   -- 배차 대기 시작 (= 조리 완료 수신)
    updated_at   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (delivery_id),
    UNIQUE KEY uk_delivery_order (order_id),                  -- 같은 주문에 배달 두 건 방지 (이벤트 중복 대비)
    KEY idx_delivery_status (status, created_at),             -- 배차 대기열 (오래된 순)
    KEY idx_delivery_robot (robot_id, status),
    CONSTRAINT fk_delivery_order FOREIGN KEY (order_id) REFERENCES orders (order_id),
    CONSTRAINT fk_delivery_robot FOREIGN KEY (robot_id) REFERENCES robot (robot_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

-- 시연용 로봇 5대 (안양 평촌·범계·안양역 일대에 흩어 둠)
INSERT INTO robot (name, status, lat, lng, battery) VALUES
    ('띱-01', 'IDLE', 37.3943000, 126.9636000, 100),   -- 평촌역
    ('띱-02', 'IDLE', 37.3897000, 126.9508000, 100),   -- 범계역
    ('띱-03', 'IDLE', 37.4013000, 126.9227000, 100),   -- 안양역
    ('띱-04', 'IDLE', 37.3925000, 126.9746000, 100),   -- 인덕원 방향
    ('띱-05', 'IDLE', 37.3986000, 126.9470000, 100);   -- 비산동