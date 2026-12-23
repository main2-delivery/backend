-- V32: 차도 로봇 없앰 (DUDU-129). 시연 범위를 보도 로봇으로 좁힘 (12/23 결정)
-- 띱-06~10(차도)도 보도 로봇으로. 위치·배터리·거점(V31)은 그대로
-- robot.type 컬럼은 이제 코드에서 안 씀. 컬럼 삭제는 데이터 손실이 따라서 마감 후에 (그때까지 기본값 SIDEWALK로 남음)
UPDATE robot SET type = 'SIDEWALK' WHERE type = 'ROAD';
