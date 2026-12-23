#!/usr/bin/env bash
# RDS 데이터 초기화 (게이트웨이에서 실행)
#   ddip     : flyway_schema_history, robot, hub 를 뺀 모든 테이블 비움 + 로봇 10대 처음 위치로 (거점은 V31이 넣은 그대로)
#   ddip_saas: tenant 비우고 가게별 스키마(ddip_store_*) 삭제
#   테이블 구조와 Flyway 기록은 남기므로 서버를 다시 켜도 마이그레이션은 다시 돌지 않음
# 사용: DB_HOST=<RDS 엔드포인트> bash reset_db.sh [seed.sql]
#   seed.sql 을 주면 비운 다음 바로 넣음
set -euo pipefail

HOST="${DB_HOST:?DB_HOST 에 RDS 엔드포인트를 넣어 주세요}"
SEED="${1:-}"
SSL=(--ssl-mode=VERIFY_IDENTITY --ssl-ca="$HOME/global-bundle.pem")

read -r -s -p "ddip 계정 비밀번호: " DDIP_PW; echo
read -r -s -p "ddip_saas 계정 비밀번호: " SAAS_PW; echo
read -r -p "ddip, ddip_saas 데이터를 전부 지웁니다. 계속하려면 yes: " OK
[ "$OK" = "yes" ] || { echo "취소"; exit 1; }

ddip_sql() { MYSQL_PWD="$DDIP_PW" mysql -h "$HOST" -u ddip "${SSL[@]}" --default-character-set=utf8mb4 ddip "$@"; }
saas_sql() { MYSQL_PWD="$SAAS_PW" mysql -h "$HOST" -u ddip_saas "${SSL[@]}" ddip_saas "$@"; }

# 1) ddip: 지울 테이블 목록을 DB에서 직접 읽음 (마이그레이션으로 테이블이 늘어도 스크립트 수정 불필요)
TABLES=$(ddip_sql -N -e "SELECT table_name FROM information_schema.tables
  WHERE table_schema = 'ddip' AND table_type = 'BASE TABLE'
    AND table_name NOT IN ('flyway_schema_history', 'robot', 'hub')")

SQL="SET FOREIGN_KEY_CHECKS = 0;"
for t in $TABLES; do SQL+=" TRUNCATE TABLE \`$t\`;"; done
SQL+=" SET FOREIGN_KEY_CHECKS = 1;"

# 로봇: 대기 상태 + V14 시연 위치로
SQL+=" UPDATE robot SET status = 'IDLE', battery = 100, version = 0,
  lat = CASE name
    WHEN '띱-01' THEN 37.3846000 WHEN '띱-02' THEN 37.3843000 WHEN '띱-03' THEN 37.3880000
    WHEN '띱-04' THEN 37.3815000 WHEN '띱-05' THEN 37.3860000 WHEN '띱-06' THEN 37.3850000
    WHEN '띱-07' THEN 37.3825000 WHEN '띱-08' THEN 37.3895000 WHEN '띱-09' THEN 37.3800000
    WHEN '띱-10' THEN 37.3870000 ELSE lat END,
  lng = CASE name
    WHEN '띱-01' THEN 126.9355000 WHEN '띱-02' THEN 126.9336000 WHEN '띱-03' THEN 126.9370000
    WHEN '띱-04' THEN 126.9390000 WHEN '띱-05' THEN 126.9310000 WHEN '띱-06' THEN 126.9400000
    WHEN '띱-07' THEN 126.9320000 WHEN '띱-08' THEN 126.9340000 WHEN '띱-09' THEN 126.9360000
    WHEN '띱-10' THEN 126.9420000 ELSE lng END;"

ddip_sql -e "$SQL"
echo "== ddip 비움: $(echo "$TABLES" | wc -w)개 테이블"

# 2) ddip_saas: 가게별 스키마 삭제 + tenant 비움
for s in $(saas_sql -N -e "SELECT schema_name FROM information_schema.schemata WHERE schema_name LIKE 'ddip\\_store\\_%'"); do
    saas_sql -e "DROP DATABASE \`$s\`"
    echo "   삭제: $s"
done
saas_sql -e "TRUNCATE TABLE tenant"
echo "== ddip_saas 비움"

# 3) 시드
if [ -n "$SEED" ]; then
    ddip_sql < "$SEED"
    echo "== 시드 적용: $SEED"
    ddip_sql -e "SELECT 'store' t, COUNT(*) FROM store UNION ALL SELECT 'menu', COUNT(*) FROM menu
                 UNION ALL SELECT 'owner', COUNT(*) FROM owner UNION ALL SELECT 'user', COUNT(*) FROM \`user\`"
fi
echo "== 완료. Redis 비우기와 서버 재시작을 이어서 하세요"