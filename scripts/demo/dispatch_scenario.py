"""
배차 방식 비교 시나리오 (#39): 로봇 위치 리셋 + 배달 N건을 한꺼번에 배차 대기(WAITING)로 만든다

배차 방식(NEAREST / HUNGARIAN)만 바꿔서 같은 상황을 두 번 돌리고, dispatch_attempt.dispatch_method 로 묶어 비교한다.
    python dispatch_scenario.py --count 10      # 로봇 리셋 + 배달 10건
    python dispatch_scenario.py --cleanup       # 이전 시나리오에서 안 끝난 배달 정리 + 로봇 리셋만
    python dispatch_scenario.py --report        # 방식별 결과 비교 출력
    python dispatch_scenario.py --demo          # 시연 녹화용: 안양역·금정역·범계역 … 역 주변 10곳으로 한꺼번에 배달 (DUDU-137)

배포 DB(RDS)에서 돌릴 때 (게이트웨이에서, 비밀번호는 직접 입력)
    python3 dispatch_scenario.py --demo --host <RDS 엔드포인트> --port 3306 --ask-password --ssl-ca ~/global-bundle.pem

순서 (배달 서버는 켜 둔 채로, 기본값 localhost:3307 DB ddip 계정 ddip/ddip)
    1. PUT /api/delivery/dispatch/strategy?method=NEAREST
    2. python dispatch_scenario.py --count 10   → 배달이 전부 끝날 때까지 대기
    3. PUT /api/delivery/dispatch/strategy?method=HUNGARIAN
    4. python dispatch_scenario.py --count 10   → 대기
    5. python dispatch_scenario.py --report

- 같은 --seed 면 매번 같은 가게·같은 배달지가 뽑힌다 (두 방식이 같은 문제를 풀게)
- 배달 행은 한 트랜잭션으로 넣는다 → 배차 스케줄러(2초 주기)가 일부만 먼저 가져가지 않게
- 배달 생성 시각을 1초씩 벌려 둔다 → "오래 기다린 순서"가 두 번 모두 같게
- 속도 시뮬레이션 스위치(REALISTIC_SPEED)는 두 번 모두 같은 값으로 둘 것

만드는 주문: 로봇 근처 가게의 기존 배달 완료 주문을 복사해서 상태만 COOKED (order_key = scenario-...)
  쿠폰·타임딜은 비움. 배달이 끝나면 정산 행(order_settlement)도 생기니 로컬에서만 쓸 것
"""

import argparse
import getpass
import math
import os
import random
import re
import sys
from datetime import datetime, timedelta
from zoneinfo import ZoneInfo

try:
    import pymysql
    import pymysql.cursors
except ImportError:
    sys.exit("pymysql 이 필요합니다:  pip install pymysql")

KEY_PREFIX = "scenario-"
ACTIVE = ("WAITING", "ASSIGNED", "DELIVERING")

# 로봇 기본 위치 (V14 명학역 일대). 시나리오마다 여기로 되돌림
ROBOT_HOME = {
    "띱-01": (37.3846000, 126.9355000),
    "띱-02": (37.3843000, 126.9336000),
    "띱-03": (37.3880000, 126.9370000),
    "띱-04": (37.3815000, 126.9390000),
    "띱-05": (37.3860000, 126.9310000),
    "띱-06": (37.3850000, 126.9400000),
    "띱-07": (37.3825000, 126.9320000),
    "띱-08": (37.3895000, 126.9340000),
    "띱-09": (37.3800000, 126.9360000),
    "띱-10": (37.3870000, 126.9420000),
}
CENTER = (37.3850, 126.9360)

# --demo 배송지 (DUDU-137): 지도에서 동네가 한눈에 보이게 역 주변 주거지로 흩어 둠. 좌표를 바꾸면 배송지가 바뀜
# (이름, 위도, 경도) - 역에서 주거지 쪽으로 200~300m 옮긴 지점
DEMO_DROPOFFS = [
    ("안양역 북쪽 아파트 단지", 37.4040, 126.9210),
    ("안양역 남쪽 안양동 아파트", 37.3990, 126.9250),
    ("명학역 동쪽 아파트 단지", 37.3850, 126.9390),
    ("명학역 서쪽 성결대 방면", 37.3835, 126.9315),
    ("금정역 서쪽 아파트 단지", 37.3735, 126.9405),
    ("금정역 동쪽 산본로 방면", 37.3705, 126.9465),
    ("범계역 아파트 단지", 37.3915, 126.9485),
    ("평촌역 아파트 단지", 37.3960, 126.9620),
    ("안양시청 앞 아파트 단지", 37.3925, 126.9545),
    ("인덕원역 아파트 단지", 37.4000, 126.9735),
]


def km(lat1, lng1, lat2, lng2):
    p1, p2 = math.radians(lat1), math.radians(lat2)
    dp, dl = math.radians(lat2 - lat1), math.radians(lng2 - lng1)
    a = math.sin(dp / 2) ** 2 + math.cos(p1) * math.cos(p2) * math.sin(dl / 2) ** 2
    return 2 * 6371.0 * math.asin(math.sqrt(a))


def columns(cur, table):
    cur.execute(f"SHOW COLUMNS FROM `{table}`")
    return [r["Field"] for r in cur.fetchall()]


def active_count(cur):
    cur.execute("SELECT COUNT(*) AS n FROM delivery WHERE status IN %s", (ACTIVE,))
    return cur.fetchone()["n"]


def cleanup(cur):
    # 이전 시나리오에서 안 끝난 배달: 배달 행 삭제 + 주문 취소 처리
    cur.execute("SELECT d.delivery_id, d.order_id FROM delivery d JOIN orders o ON o.order_id = d.order_id "
                "WHERE d.status IN %s AND o.order_key LIKE %s", (ACTIVE, KEY_PREFIX + "%"))
    rows = cur.fetchall()
    if rows:
        cur.execute("DELETE FROM delivery WHERE delivery_id IN %s", ([r["delivery_id"] for r in rows],))
        cur.execute("UPDATE orders SET status = 'CANCELED', canceled_at = NOW(), cancel_reason = '시나리오 정리' "
                    "WHERE order_id IN %s", ([r["order_id"] for r in rows],))
    print(f"  안 끝난 시나리오 배달 {len(rows)}건 정리")
    if rows:
        print("  ※ 배달 서버 메모리에 남은 경로·위치가 있을 수 있으니 배달 서버를 한 번 재시작하세요")


def reset_robots(cur):
    for name, (lat, lng) in ROBOT_HOME.items():
        cur.execute("UPDATE robot SET status = 'IDLE', battery = 100, lat = %s, lng = %s WHERE name = %s",
                    (lat, lng, name))
    print(f"  로봇 {len(ROBOT_HOME)}대 기본 위치·IDLE·배터리 100으로 리셋")


def pick_templates(cur, count, radius_km, seed):
    # 로봇 근처 가게의 배달 완료 주문 중 가게별 하나씩
    lat0, lng0 = CENTER
    d = radius_km / 111.0 * 1.3
    cur.execute("SELECT MIN(o.order_id) AS order_id, o.store_id, s.lat, s.lng FROM orders o "
                "JOIN store s ON s.store_id = o.store_id "
                "WHERE o.status = 'DELIVERED' AND o.order_key NOT LIKE %s "
                "AND s.lat BETWEEN %s AND %s AND s.lng BETWEEN %s AND %s "
                "GROUP BY o.store_id, s.lat, s.lng ORDER BY o.store_id",
                (KEY_PREFIX + "%", lat0 - d, lat0 + d, lng0 - d, lng0 + d))
    near = [r for r in cur.fetchall() if km(lat0, lng0, float(r["lat"]), float(r["lng"])) <= radius_km]
    if len(near) < count:
        sys.exit(f"근처({radius_km}km) 배달 완료 주문이 있는 가게가 {len(near)}곳뿐입니다. --count 를 줄이거나 --radius 를 늘리세요.")
    return random.Random(seed).sample(near, count)


def pick_demo_templates(cur, radius_km, seed, count):
    # 시연 녹화용: 로봇 중심(명학역)에서 가까운 배송지 count 곳 → 배송지마다 가장 가까운 가게(1km 이상, 지도에서 잘 보이게)의 주문을 복사
    #   복사할 주문: 접수 이후 상태(취소·거절·결제 전 제외) 중 가게별 가장 오래된 것 → 메뉴·금액이 실제 주문과 같음
    #   가게는 되도록 겹치지 않게 (모자라면 다시 씀)
    lat0, lng0 = CENTER
    dropoffs = sorted(DEMO_DROPOFFS, key=lambda p: km(lat0, lng0, p[1], p[2]))[:max(1, count)]
    lats = [p[1] for p in dropoffs]
    lngs = [p[2] for p in dropoffs]
    pad = 3.0 / 111.0
    cur.execute("SELECT MIN(o.order_id) AS order_id, o.store_id, s.lat, s.lng FROM orders o "
                "JOIN store s ON s.store_id = o.store_id "
                "WHERE o.status IN ('ACCEPTED', 'COOKING', 'COOKED', 'DELIVERING', 'DELIVERED') "
                "AND o.order_key NOT LIKE %s "
                "AND EXISTS (SELECT 1 FROM order_item oi WHERE oi.order_id = o.order_id) "
                "AND s.lat BETWEEN %s AND %s AND s.lng BETWEEN %s AND %s "
                "GROUP BY o.store_id, s.lat, s.lng ORDER BY o.store_id",
                (KEY_PREFIX + "%", min(lats) - pad, max(lats) + pad, min(lngs) - pad * 1.3, max(lngs) + pad * 1.3))
    stores = cur.fetchall()
    print(f"  배송지 {len(dropoffs)}곳, 주변 후보 가게 {len(stores)}곳")
    used = set()
    templates = []
    for label, lat, lng in dropoffs:
        near = sorted((r for r in stores if 1.0 <= km(lat, lng, float(r["lat"]), float(r["lng"])) <= 3.5),
                      key=lambda r: km(lat, lng, float(r["lat"]), float(r["lng"])))
        if not near:
            print(f"  건너뜀: {label} 근처 3.5km 안에 주문 이력이 있는 가게가 없음")
            continue
        fresh = [r for r in near if r["store_id"] not in used]
        store = (fresh or near)[0]
        used.add(store["store_id"])
        print(f"  {label} ← 가게 {store['store_id']} ({km(lat, lng, float(store['lat']), float(store['lng'])):.1f}km)")
        templates.append({**store, "dropoff": (label, lat, lng)})
    if not templates:
        sys.exit("배송지 근처에 쓸 수 있는 가게가 없습니다. 주문 이력이 있는 가게가 있는지 확인하세요.")
    return templates


def create_deliveries(cur, templates):
    order_cols = columns(cur, "orders")
    item_cols = [c for c in columns(cur, "order_item") if c != "order_item_id"]
    insert_cols = [c for c in order_cols if c != "order_id"]
    # 서버(게이트웨이)는 UTC 라서 한국 시간으로 맞춤 → DB 시각은 서버들이 쓰는 한국 시간과 같아야 대기 시간·매출 시각이 안 틀어짐
    now = datetime.now(ZoneInfo("Asia/Seoul")).replace(tzinfo=None, microsecond=0)
    run = now.strftime("%Y%m%d%H%M%S")
    base = now - timedelta(seconds=len(templates) + 5)

    for n, t in enumerate(templates, start=1):
        cur.execute("SELECT * FROM orders WHERE order_id = %s", (t["order_id"],))
        row = cur.fetchone()
        created = base + timedelta(seconds=n)
        overrides = {
            "order_key": f"{KEY_PREFIX}{run}-{n:02d}",
            "status": "COOKED",
            "created_at": created, "updated_at": created, "accepted_at": created, "cooked_at": created,
            "completed_at": None, "canceled_at": None, "cancel_reason": None,
            "coupon_id": None, "time_deal_id": None, "version": 0,
        }
        dropoff_lat, dropoff_lng = row["delivery_lat"], row["delivery_lng"]
        if "dropoff" in t:   # --demo: 정해 둔 배송지로 (주문의 배달지 주소·좌표도 같이 바꿈)
            label, dropoff_lat, dropoff_lng = t["dropoff"]
            overrides.update({"delivery_address": f"{label} (시연)", "delivery_address_detail": None,
                              "delivery_lat": dropoff_lat, "delivery_lng": dropoff_lng})
        values = [overrides[c] if c in overrides else row[c] for c in insert_cols]
        cur.execute(f"INSERT INTO orders ({', '.join('`' + c + '`' for c in insert_cols)}) "
                    f"VALUES ({', '.join(['%s'] * len(insert_cols))})", values)
        new_order_id = cur.lastrowid

        cur.execute("SELECT * FROM order_item WHERE order_id = %s", (t["order_id"],))
        for item in cur.fetchall():
            item_values = [new_order_id if c == "order_id" else item[c] for c in item_cols]
            cur.execute(f"INSERT INTO order_item ({', '.join('`' + c + '`' for c in item_cols)}) "
                        f"VALUES ({', '.join(['%s'] * len(item_cols))})", item_values)

        cur.execute("INSERT INTO delivery (order_id, status, pickup_lat, pickup_lng, dropoff_lat, dropoff_lng, created_at) "
                    "VALUES (%s, 'WAITING', %s, %s, %s, %s, %s)",
                    (new_order_id, t["lat"], t["lng"], dropoff_lat, dropoff_lng, created))
    print(f"  배달 {len(templates)}건 배차 대기(WAITING) 생성 (order_key {KEY_PREFIX}{run}-NN)")


def report(cur):
    # 배차 방식별: 수락된 시도의 로봇→가게 거리, 배달 단계별 시간 (시연 배속 기준 초)
    cur.execute(
        "SELECT a.dispatch_method AS method, COUNT(*) AS deliveries, "
        "  SUM(a.distance_m) AS total_pickup_m, ROUND(AVG(a.distance_m)) AS avg_pickup_m, "
        "  ROUND(AVG(TIMESTAMPDIFF(SECOND, d.created_at, d.assigned_at))) AS avg_wait_s, "
        "  ROUND(AVG(TIMESTAMPDIFF(SECOND, d.assigned_at, d.started_at))) AS avg_to_store_s, "
        "  ROUND(AVG(TIMESTAMPDIFF(SECOND, d.created_at, d.completed_at))) AS avg_total_s "
        "FROM dispatch_attempt a "
        "JOIN orders o ON o.order_id = a.order_id "
        "JOIN delivery d ON d.order_id = a.order_id "
        "WHERE a.result = 'ACCEPTED' AND o.order_key LIKE %s "
        "GROUP BY a.dispatch_method", (KEY_PREFIX + "%",))
    rows = cur.fetchall()
    if not rows:
        print("시나리오 배차 기록이 없습니다.")
        return
    print(f"{'방식':10s} {'배달':>4s} {'픽업거리합(m)':>12s} {'평균(m)':>8s} {'배차대기(s)':>10s} {'가게까지(s)':>10s} {'완료까지(s)':>10s}")
    for r in rows:
        print(f"{r['method']:10s} {r['deliveries']:>4d} {r['total_pickup_m'] or 0:>12,} {r['avg_pickup_m'] or 0:>8} "
              f"{r['avg_wait_s'] or '-':>10} {r['avg_to_store_s'] or '-':>10} {r['avg_total_s'] or '-':>10}")
    print("※ 시간은 시연 배속(time-scale) 기준. 완료 전 배달은 시간 평균에서 빠짐")


def main():
    ap = argparse.ArgumentParser(description="배차 방식 비교 시나리오 (#39)")
    ap.add_argument("--host", default="localhost")
    ap.add_argument("--port", type=int, default=3307)
    ap.add_argument("--user", default="ddip")
    ap.add_argument("--password", default="ddip")
    ap.add_argument("--database", default="ddip")
    ap.add_argument("--count", type=int, default=None, help="한꺼번에 만들 배달 수 (기본 10, --demo 는 4)")
    ap.add_argument("--radius", type=float, default=2.0, help="로봇 중심에서 가게까지 최대 km (기본 2.0)")
    ap.add_argument("--seed", type=int, default=39, help="같은 값이면 같은 가게·배달지 (기본 39)")
    ap.add_argument("--cleanup", action="store_true", help="안 끝난 시나리오 배달 정리 + 로봇 리셋만")
    ap.add_argument("--report", action="store_true", help="방식별 결과 비교만 출력")
    ap.add_argument("--demo", action="store_true", help="시연 녹화용: 역 주변 10곳(DEMO_DROPOFFS)으로 한꺼번에 배달")
    ap.add_argument("--keep-robots", action="store_true", help="로봇 위치·배터리를 리셋하지 않음 (거점에 모인 그대로 출발)")
    ap.add_argument("--ask-password", action="store_true", help="비밀번호를 화면에 안 보이게 직접 입력 (배포 DB)")
    ap.add_argument("--ssl-ca", help="RDS 인증서 경로 (예: ~/global-bundle.pem). 주면 SSL 로 접속")
    a = ap.parse_args()
    if a.ask_password:
        a.password = getpass.getpass("DB 비밀번호: ")
    if not re.fullmatch(r"\w+", a.database):
        sys.exit("데이터베이스 이름은 영문·숫자·_ 만 쓸 수 있습니다.")

    ssl = {"ca": os.path.expanduser(a.ssl_ca)} if a.ssl_ca else None
    conn = pymysql.connect(host=a.host, port=a.port, user=a.user, password=a.password, database=a.database,
                           charset="utf8mb4", autocommit=False, cursorclass=pymysql.cursors.DictCursor, ssl=ssl)
    cur = conn.cursor()
    try:
        if a.report:
            report(cur)
            return
        if a.cleanup:
            cleanup(cur)
            reset_robots(cur)
            conn.commit()
            return

        if active_count(cur) > 0:
            sys.exit("진행 중인 배달이 있습니다. 끝날 때까지 기다리거나 --cleanup 을 먼저 실행하세요.")
        if a.demo:
            templates = pick_demo_templates(cur, a.radius, a.seed, a.count or 4)
        else:
            templates = pick_templates(cur, a.count, a.radius, a.seed)
        if not a.keep_robots:
            reset_robots(cur)
        create_deliveries(cur, templates)
        conn.commit()   # 로봇 리셋 + 배달 생성을 한 번에 → 스케줄러는 전부 한꺼번에 봄
        print("완료. 배달이 끝나면 방식을 바꿔 다시 실행하고, 마지막에 --report")
    except Exception:
        conn.rollback()
        raise
    finally:
        conn.close()


if __name__ == "__main__":
    main()
