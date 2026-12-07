"""
CSV(store/menu/review) → 내 MySQL 에 데이터 넣기 (데이터만)

테이블은 Flyway(V0__init_schema.sql)가 만든다. 이 스크립트는 테이블을 만들지 않는다.

순서
    1) docker compose up -d mysql
    2) ./gradlew :owner-server:bootRun   (Flyway 가 테이블 생성, 로그에 "now at version v0" 확인 후 종료해도 됨)
    3) pip install pymysql
    4) python load_db.py                 (기본값: localhost:3307, DB ddip, 계정 ddip/ddip — docker-compose 와 같음)

옵션
    python load_db.py --replace          # 넣었던 데이터를 비우고 다시 넣기 (테이블·Flyway 기록은 유지)
    python load_db.py --host 127.0.0.1 --port 3307 --user ddip --password ddip --database ddip

CSV 의 빈 칸은 NULL 로 들어간다.
테이블에 없는 CSV 컬럼(review.csv 의 visited 등)은 건너뛴다.

CSV 적재 뒤: 가게 운영 정보(store_id 기준 임의 값)를 채우고, 가게마다 업주 계정(로그인 owner00001~, 비밀번호 1234)을 연결한다 (--no-owners 로 생략).
"""

import argparse
import csv
import re
import sys
from pathlib import Path

try:
    import pymysql
except ImportError:
    sys.exit("pymysql 이 필요합니다:  pip install pymysql")

HERE = Path(__file__).resolve().parent
TABLES = ["store", "menu", "review"]          # 넣는 순서 (외래키)
# --replace 때 비우는 테이블 (자식 → 부모 순서). flyway_schema_history 는 건드리지 않는다.
#   store·menu·orders·payment·review·owner 를 가리키는 테이블(V11 기준)도 같이 비운다.
#   (외래키 검사를 잠시 끄고 지우므로, 빠뜨리면 없는 가게·주문을 가리키는 줄이 남는다. DB에 없는 테이블은 건너뜀)
CLEAR_TABLES = [
    "store_closure", "favorite_store", "review_image", "review",
    "payment_reconciliation", "payment_cancel", "payment",
    "delivery", "notification", "order_item", "orders",
    "menu", "store", "owner",
]
BATCH = 2000

# 업주 계정: 비밀번호 "1234" 의 BCrypt 해시, 로그인 ID 는 owner + 5자리 순번, 휴대전화는 발급되지 않는 0100 대역
OWNER_PASSWORD_HASH = "$2a$10$hVlvaJJrYmvOp1cAeXNHSOJN31GvatwKhOUjLywW97jVOh/mMVD1W"
OWNER_LOGIN_ID_PREFIX = "owner"
OWNER_PHONE_PREFIX = "0100"


def table_columns(cur, table):
    cur.execute(
        "SELECT COLUMN_NAME FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = %s",
        (table,))
    return {c[0].lower() for c in cur.fetchall()}


def load(cur, table):
    with (HERE / f"{table}.csv").open(encoding="utf-8-sig", newline="") as f:
        rows = csv.reader(f)
        header = [h.strip() for h in next(rows)]
        have = table_columns(cur, table)
        keep = [i for i, h in enumerate(header) if h.lower() in have]
        skipped = [h for h in header if h.lower() not in have]
        if skipped:
            print(f"  {table}: 테이블에 없는 CSV 컬럼 건너뜀 → {', '.join(skipped)}")
        cols = [header[i] for i in keep]
        sql = f"INSERT INTO `{table}` ({', '.join(cols)}) VALUES ({', '.join(['%s'] * len(cols))})"
        n, batch = 0, []
        for r in rows:
            batch.append([r[i] if r[i] != "" else None for i in keep])
            if len(batch) >= BATCH:
                cur.executemany(sql, batch)
                n += len(batch)
                batch = []
                print(f"\r  {table}: {n:,}", end="", flush=True)
        if batch:
            cur.executemany(sql, batch)
            n += len(batch)
    print(f"\r  {table}: {n:,} 행")
    return n


def fill_store_info(cur):
    """수집 가게의 빈 운영 정보를 store_id 기준 임의 값으로 채운다."""
    have = table_columns(cur, "store")
    sets = [
        "min_order_amount = ELT(MOD(store_id, 4) + 1, 10000, 12000, 15000, 18000)",
        "delivery_fee     = ELT(MOD(store_id DIV 4, 5) + 1, 0, 1000, 2000, 3000, 4000)",
        "open_time        = ELT(MOD(store_id DIV 7, 3) + 1, '09:00:00', '10:00:00', '11:00:00')",
        "close_time       = ELT(MOD(store_id DIV 11, 3) + 1, '21:00:00', '22:00:00', '23:00:00')",
    ]
    if "delivery_radius_m" in have:
        sets.append("delivery_radius_m = ELT(MOD(store_id DIV 13, 4) + 1, 1500, 2000, 3000, 4000)")
    else:
        print("  store: delivery_radius_m 컬럼 없음 → 배달 반경 건너뜀 (V1 마이그레이션 필요)")
    if "business_number" in have:
        sets.append(
            "business_number = CONCAT(100 + MOD(store_id, 900), '-', "
            "LPAD(MOD(store_id DIV 900, 100), 2, '0'), '-', "
            "LPAD(MOD(store_id DIV 90000, 100000), 5, '0'))")
    else:
        print("  store: business_number 컬럼 없음 → 사업자등록번호 건너뜀 (V1 마이그레이션 필요)")
    cur.execute(f"UPDATE store SET {', '.join(sets)}")
    print(f"  store: 운영 정보 채움 {cur.rowcount:,} 행")


def create_owners(cur):
    """업주 없는 가게마다 업주 계정을 만들고 owner_id 로 연결한다."""
    numbered = ("SELECT store_id, store_name, ROW_NUMBER() OVER (ORDER BY store_id) AS rn "
                "FROM store WHERE owner_id IS NULL")
    if "login_id" in table_columns(cur, "owner"):
        cur.execute(
            "INSERT INTO owner (login_id, phone, password_hash, name) "
            "SELECT CONCAT(%s, LPAD(t.rn, 5, '0')), CONCAT(%s, LPAD(t.rn, 7, '0')), %s, "
            f"CONCAT(LEFT(t.store_name, 45), ' 사장님') FROM ({numbered}) t",
            (OWNER_LOGIN_ID_PREFIX, OWNER_PHONE_PREFIX, OWNER_PASSWORD_HASH))
    else:
        print("  owner: login_id 컬럼 없음 → 휴대전화만 넣음 (V2 마이그레이션 필요)")
        cur.execute(
            "INSERT INTO owner (phone, password_hash, name) "
            f"SELECT CONCAT(%s, LPAD(t.rn, 7, '0')), %s, CONCAT(LEFT(t.store_name, 45), ' 사장님') "
            f"FROM ({numbered}) t",
            (OWNER_PHONE_PREFIX, OWNER_PASSWORD_HASH))
    made = cur.rowcount
    cur.execute(
        "UPDATE store s "
        f"JOIN ({numbered}) t ON t.store_id = s.store_id "
        "JOIN owner o ON o.phone = CONCAT(%s, LPAD(t.rn, 7, '0')) "
        "SET s.owner_id = o.owner_id",
        (OWNER_PHONE_PREFIX,))
    print(f"  owner: 계정 {made:,} 개 생성, 가게 {cur.rowcount:,} 곳 연결 (로그인 owner00001~, 비밀번호 1234)")
    return made


def main():
    ap = argparse.ArgumentParser(description="CSV → MySQL 데이터 적재 (테이블은 Flyway 가 생성)")
    ap.add_argument("--host", default="localhost")
    ap.add_argument("--port", type=int, default=3307)
    ap.add_argument("--user", default="ddip")
    ap.add_argument("--password", default="ddip")
    ap.add_argument("--database", default="ddip")
    ap.add_argument("--replace", action="store_true", help="기존 데이터를 비우고 다시 넣기")
    ap.add_argument("--no-owners", action="store_true", help="업주 계정 생성·가게 연결을 하지 않음")
    a = ap.parse_args()
    if not re.fullmatch(r"\w+", a.database):
        sys.exit("데이터베이스 이름은 영문·숫자·_ 만 쓸 수 있습니다.")

    conn = pymysql.connect(host=a.host, port=a.port, user=a.user, password=a.password,
                           database=a.database, charset="utf8mb4", autocommit=False)
    cur = conn.cursor()

    cur.execute("SHOW TABLES")
    existing = {t[0].lower() for t in cur.fetchall()}
    missing = [t for t in TABLES if t not in existing]
    if missing:
        sys.exit(f"테이블이 없습니다: {', '.join(missing)}\n"
                 "서버(owner-server 또는 customer-server)를 한 번 실행해 Flyway 로 테이블을 먼저 만드세요.")

    cur.execute("SELECT COUNT(*) FROM store")
    if cur.fetchone()[0] > 0:
        if not a.replace:
            sys.exit("이미 데이터가 있습니다. 비우고 다시 넣으려면 --replace 를 붙이세요.")
        cur.execute("SET FOREIGN_KEY_CHECKS = 0")
        for t in CLEAR_TABLES:
            if t in existing:
                cur.execute(f"TRUNCATE TABLE `{t}`")
        cur.execute("SET FOREIGN_KEY_CHECKS = 1")
        print("기존 데이터 삭제 완료")

    try:
        counts = {t: load(cur, t) for t in TABLES}
        fill_store_info(cur)
        owners = 0 if a.no_owners else create_owners(cur)
        conn.commit()
    except Exception:
        conn.rollback()
        raise
    for t, n in counts.items():
        cur.execute(f"SELECT COUNT(*) FROM `{t}`")
        got = cur.fetchone()[0]
        print(f"확인 {t}: CSV {n:,} / DB {got:,} {'OK' if got == n else '불일치!'}")
    if not a.no_owners:
        cur.execute("SELECT COUNT(*) FROM store WHERE owner_id IS NULL")
        left = cur.fetchone()[0]
        print(f"확인 owner: 생성 {owners:,} / 업주 없는 가게 {left:,} {'OK' if left == 0 else '불일치!'}")
    conn.close()


if __name__ == "__main__":
    main()