#!/usr/bin/env bash
# GitHub Actions에서 실행: 서버마다 SSM으로 deploy.sh를 돌리고, 끝날 때까지 기다렸다가 결과를 출력
# 필요한 환경변수: BUCKET, PREFIX(backend/<커밋>), 인스턴스 ID 3개
set -euo pipefail
: "${BUCKET:?}" "${PREFIX:?}" "${CUSTOMER_INSTANCE_ID:?}" "${OWNER_INSTANCE_ID:?}" "${DELIVERY_INSTANCE_ID:?}"

# 15분짜리 임시 다운로드 주소 (서버에 S3 권한·aws cli가 없어도 curl로 받음)
presign() {
  aws s3 presign "s3://${BUCKET}/${PREFIX}/$1" --expires-in 900
}

# 사용: deploy_to <인스턴스ID> <서비스:포트> [<서비스:포트> ...]
deploy_to() {
  local instance="$1"
  shift

  local commands=("set -e" "curl -fsSL '$(presign deploy.sh)' -o /tmp/ddip-deploy.sh")
  for item in "$@"; do
    local service="${item%%:*}"
    local port="${item##*:}"
    commands+=("bash /tmp/ddip-deploy.sh ${service} ${port} '$(presign "${service}.jar")'")
  done

  local params
  params=$(jq -n --args '{commands: $ARGS.positional, executionTimeout: ["900"]}' "${commands[@]}")

  local command_id
  command_id=$(aws ssm send-command \
    --instance-ids "$instance" \
    --document-name AWS-RunShellScript \
    --comment "ddip ${PREFIX}" \
    --parameters "$params" \
    --query Command.CommandId --output text)
  echo "▶ $* → ${instance} (command ${command_id})"

  # 5초마다 상태 확인, 최대 15분
  local status="Pending"
  for i in $(seq 1 180); do
    sleep 5
    status=$(aws ssm get-command-invocation --command-id "$command_id" --instance-id "$instance" \
      --query Status --output text 2>/dev/null || echo "Pending")
    case "$status" in
      Success|Failed|Cancelled|TimedOut) break ;;
    esac
  done

  aws ssm get-command-invocation --command-id "$command_id" --instance-id "$instance" \
    --query StandardOutputContent --output text
  if [ "$status" != "Success" ]; then
    aws ssm get-command-invocation --command-id "$command_id" --instance-id "$instance" \
      --query StandardErrorContent --output text
    echo "✖ 배포 실패: $* (${status})"
    exit 1
  fi
  echo "✔ $* 완료"
}

# delivery 먼저: 새 Flyway 마이그레이션이 있으면 한 대가 먼저 적용하도록
deploy_to "$DELIVERY_INSTANCE_ID" delivery:8083
deploy_to "$CUSTOMER_INSTANCE_ID" customer:8081
deploy_to "$OWNER_INSTANCE_ID" owner:8082 store:8084