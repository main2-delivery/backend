#!/usr/bin/env bash
# 로컬 docker DB(ddip-mysql)에서 시연용 데이터만 골라 seed.sql 을 만든다
# 사용 (backend 폴더, Git Bash): bash scripts/seed/export_seed.sh [반경m]
#   반경 기본 3000 (명학역 기준). 0 이면 전체 가게
# 결과: scripts/seed/seed.sql  (수집 데이터라 깃에 올리지 않음 - .gitignore)
set -euo pipefail

RADIUS="${1:-3000}"
CENTER_LAT=37.3846167   # 명학역
CENTER_LNG=126.9354778
OUT="$(dirname "$0")/seed.sql"

# 로컬 DB 계정 (docker-compose 기본값)
DB_USER=ddip
DB_PASS=ddip
DB_NAME=ddip

# 데이터만(INSERT) 뽑기. 컬럼 이름을 같이 적어서(complete-insert) 컬럼 순서가 달라도 맞게 들어가게
DUMP=(docker exec ddip-mysql mysqldump -u"$DB_USER" -p"$DB_PASS"
      --no-tablespaces --single-transaction --skip-lock-tables
      --no-create-info --complete-insert --skip-triggers
      --skip-add-locks --skip-comments --default-character-set=utf8mb4
      "$DB_NAME")

if [ "$RADIUS" = "0" ]; then
    STORE_WHERE="1=1"
else
    STORE_WHERE="ST_Distance_Sphere(POINT(lng, lat), POINT($CENTER_LNG, $CENTER_LAT)) <= $RADIUS"
fi
IN_STORE="store_id IN (SELECT store_id FROM store WHERE $STORE_WHERE)"
CRAWLED_REVIEW="$IN_STORE AND user_id IS NULL AND order_id IS NULL"

echo "== 로컬 DB 마이그레이션 버전 (RDS는 main 기준 V14)"
docker exec ddip-mysql mysql -u"$DB_USER" -p"$DB_PASS" "$DB_NAME" -N -e \
  "SELECT version, description FROM flyway_schema_history WHERE success = 1 ORDER BY installed_rank DESC LIMIT 3" 2>/dev/null

echo "== 뽑을 가게 수 (반경 ${RADIUS}m)"
docker exec ddip-mysql mysql -u"$DB_USER" -p"$DB_PASS" "$DB_NAME" -N -e \
  "SELECT COUNT(*) FROM store WHERE $STORE_WHERE" 2>/dev/null

{
    echo "-- 띱 시연 시드 (생성: $(date '+%Y-%m-%d %H:%M'), 명학역 반경 ${RADIUS}m)"
    echo "SET NAMES utf8mb4;"
    echo "SET FOREIGN_KEY_CHECKS = 0;"
} > "$OUT"

"${DUMP[@]}" store_category                                                        2>/dev/null >> "$OUT"
"${DUMP[@]}" owner --where="owner_id IN (SELECT owner_id FROM store WHERE $STORE_WHERE AND owner_id IS NOT NULL)" 2>/dev/null >> "$OUT"
"${DUMP[@]}" store --where="$STORE_WHERE"                                          2>/dev/null >> "$OUT"
"${DUMP[@]}" menu --where="$IN_STORE AND is_deleted = 0"                           2>/dev/null >> "$OUT"
"${DUMP[@]}" review --where="$CRAWLED_REVIEW"                                      2>/dev/null >> "$OUT"
"${DUMP[@]}" review_image --where="review_id IN (SELECT review_id FROM review WHERE $CRAWLED_REVIEW)" 2>/dev/null >> "$OUT"
"${DUMP[@]}" store_closure --where="$IN_STORE"                                     2>/dev/null >> "$OUT"

cat >> "$OUT" <<'SQL'

SET FOREIGN_KEY_CHECKS = 1;

-- 로컬에서 올린 사진 주소를 배포 주소로 (파일은 owner 서버 uploads/images 로 따로 복사)
UPDATE store        SET image_url = REPLACE(image_url, 'http://localhost:8082', 'https://dips-delivery.site') WHERE image_url LIKE 'http://localhost:8082%';
UPDATE menu         SET image_url = REPLACE(image_url, 'http://localhost:8082', 'https://dips-delivery.site') WHERE image_url LIKE 'http://localhost:8082%';
UPDATE review_image SET image_url = REPLACE(image_url, 'http://localhost:8082', 'https://dips-delivery.site') WHERE image_url LIKE 'http://localhost:8082%';

-- 시연 고객 1명. 비밀번호는 점주 계정과 같은 값 (해시를 그대로 복사)
INSERT INTO `user` (login_id, phone, password_hash, name, nickname)
SELECT 'customer01', '01000000001', password_hash, '시연 고객', '시연고객'
FROM owner ORDER BY owner_id LIMIT 1;
SQL

echo "== 완료: $OUT ($(wc -c < "$OUT") bytes)"
grep -c "^INSERT" "$OUT" | xargs echo "INSERT 문 수:"