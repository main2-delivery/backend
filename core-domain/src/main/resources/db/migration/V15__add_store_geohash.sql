-- V15: 가게 위치 칸 이름(Geohash) (DUDU-38)
-- geohash : 가게 좌표의 6글자 칸 이름 (위도 37도에서 약 1.0km x 0.6km 칸)
--           새 가게·주소 변경은 StoreEntity 에서 자동 계산, 기존 가게는 아래 UPDATE 로 채움
-- 조회     : 고객 위치 +- 최대 반경 네모를 덮는 칸들로 WHERE geohash IN (...) → 그 후보만 직선거리 판정

ALTER TABLE store
    ADD COLUMN geohash CHAR(6) NULL AFTER lng,
    ADD KEY idx_store_geohash (geohash),                  -- 칸 이름으로 가게 후보 조회
    ADD KEY idx_store_delivery_radius (delivery_radius_m); -- MAX(delivery_radius_m) 를 인덱스 끝값으로 바로 읽음

-- 기존 가게 채우기. MySQL 내장 ST_GeoHash(경도, 위도, 글자수) 사용 (경도가 먼저)
UPDATE store
SET geohash = ST_GeoHash(lng, lat, 6)
WHERE geohash IS NULL;