-- 로봇 종류 (#109): SIDEWALK 보도 로봇(보행자 경로) / ROAD 차도 로봇(자동차 경로)
-- 기존 로봇(띱-01~05)은 기본값으로 전부 SIDEWALK가 됨
ALTER TABLE robot
    ADD COLUMN type VARCHAR(20) NOT NULL DEFAULT 'SIDEWALK' AFTER name;

-- 시연 장소: 명학역(안양 만안구) 반경 약 500m. 보도 5대 / 차도 5대
-- 충전소 위치는 나중에 주문 위치 군집화로 정함 (그때 로봇 대기 위치도 충전소로 옮김)

-- 보도 로봇: 기존 5대 위치를 명학역 근처로 옮김
UPDATE robot SET lat = 37.3846000, lng = 126.9355000 WHERE name = '띱-01';   -- 명학역 앞
UPDATE robot SET lat = 37.3843000, lng = 126.9336000 WHERE name = '띱-02';   -- 성결대·안양아트센터 정류장
UPDATE robot SET lat = 37.3880000, lng = 126.9370000 WHERE name = '띱-03';   -- 명학역 북쪽
UPDATE robot SET lat = 37.3815000, lng = 126.9390000 WHERE name = '띱-04';   -- 명학역 남동쪽
UPDATE robot SET lat = 37.3860000, lng = 126.9310000 WHERE name = '띱-05';   -- 명학역 서쪽

-- 차도 로봇 5대 추가
INSERT INTO robot (name, type, status, lat, lng, battery) VALUES
    ('띱-06', 'ROAD', 'IDLE', 37.3850000, 126.9400000, 100),   -- 명학역 동쪽 도로
    ('띱-07', 'ROAD', 'IDLE', 37.3825000, 126.9320000, 100),   -- 명학역 남서쪽 도로
    ('띱-08', 'ROAD', 'IDLE', 37.3895000, 126.9340000, 100),   -- 명학역 북서쪽 도로
    ('띱-09', 'ROAD', 'IDLE', 37.3800000, 126.9360000, 100),   -- 명학역 남쪽 도로
    ('띱-10', 'ROAD', 'IDLE', 37.3870000, 126.9420000, 100);   -- 명학역 북동쪽 도로