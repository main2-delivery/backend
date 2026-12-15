#!/usr/bin/env bash
# 서버 안에서 실행: jar 교체 → 재시작 → health UP 확인 → 실패하면 이전 jar로 되돌림
# 사용: deploy.sh <서비스> <포트> <jar 주소>
#   예: deploy.sh customer 8081 "https://...presigned..."
# SSM이 root로 실행. 파일 주인은 ubuntu로 맞춤 (systemd가 ubuntu로 실행)
set -euo pipefail

SERVICE="$1"
PORT="$2"
JAR_URL="$3"
APP_DIR="/home/ubuntu/apps/${SERVICE}"
UNIT="ddip-${SERVICE}"

echo "[${SERVICE}] jar 받기"
curl -fsSL "$JAR_URL" -o "${APP_DIR}/app.jar.new"
chown ubuntu:ubuntu "${APP_DIR}/app.jar.new"

# 지금 jar를 보관해 둠 (새 jar가 안 뜨면 이걸로 되돌림)
if [ -f "${APP_DIR}/app.jar" ]; then
  cp -p "${APP_DIR}/app.jar" "${APP_DIR}/app.jar.bak"
fi
mv "${APP_DIR}/app.jar.new" "${APP_DIR}/app.jar"

echo "[${SERVICE}] 재시작"
systemctl restart "$UNIT"

# 5초마다 최대 3분 동안 health 확인 (켜지는 데 30초~1분)
for i in $(seq 1 36); do
  sleep 5
  if curl -fs "http://localhost:${PORT}/actuator/health" | grep -q '"status":"UP"'; then
    echo "[${SERVICE}] UP (${i}번째 확인)"
    exit 0
  fi
done

echo "[${SERVICE}] 3분 안에 UP이 안 됨 → 이전 jar로 되돌림"
journalctl -u "$UNIT" -n 50 --no-pager || true
if [ -f "${APP_DIR}/app.jar.bak" ]; then
  mv "${APP_DIR}/app.jar.bak" "${APP_DIR}/app.jar"
  systemctl restart "$UNIT"
fi
exit 1