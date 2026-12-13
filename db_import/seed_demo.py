"""
시연·테스트용 데이터 채우기: 고객·점주·주문을 만들고 수집 리뷰에 연결한다 (#75)

load_db.py 로 가게·메뉴·리뷰를 넣은 다음에 한 번 실행한다.
    python seed_demo.py                  # 기본값: localhost:3307, DB ddip, 계정 ddip/ddip
    python seed_demo.py --replace        # 이 스크립트가 넣은 데이터만 지우고 다시 넣기

만드는 것 (고정 시드라 모든 PC에서 같은 데이터)
    고객  test01 (시연용, 안양 주소) + user0001 ~ user3000, 주소 1개씩
    점주  owner01 (시연용, 안양 치킨집 3곳) + owner0001 ~ owner0299, 가게 1~3곳씩 (안양 가게는 전부 점주 있음)
    카테고리  14개(치킨·분식·…·아시안)를 만들고, 카테고리가 없는 가게 전부에 하나씩 연결 (규칙: store_category.py)
    금액  점주가 없는 가게(수집 가게)의 최소주문금액·배달팁 (앱에서 가입한 점주의 가게는 건드리지 않음)
          최소주문금액 = 카테고리별 범위 안에서 1,000원 단위 무작위 (12,000 ~ 20,000원)
          배달팁      = 0 · 1,000 · 2,000 · 3,000원 중 무작위
    주문  수집 리뷰마다 배달 완료(DELIVERED) 주문 1건 + 메뉴 1~3개 (가격 있는 메뉴가 없는 가게는 주문 없이 작성자만)
    리뷰  작성자·주문 연결, 작성 시각 = review.csv 의 방문일 + 주문 완료 뒤 시간
    비밀번호는 전부 test1234!

별점 없는 리뷰(rating NULL)는 실제 데이터라 그대로 둔다 (화면에서 "별점 없음").
"""

import argparse
import csv
import random
import re
import sys
from datetime import datetime, timedelta
from pathlib import Path

try:
    import pymysql
except ImportError:
    sys.exit("pymysql 이 필요합니다:  pip install pymysql")

from store_category import DISPLAY_ORDER, classify

HERE = Path(__file__).resolve().parent
SEED = 20261130
BATCH = 2000

USER_COUNT = 3000
OWNER_COUNT = 300                       # owner01 포함
PASSWORD_HASH = "$2a$10$Ti/fz2I37YBI0UDKhS3vPOPyoudYOuZu7CU6U.oXKim.BkGZWBYwO"   # test1234! (BCrypt)

DEMO_CITY = "경기도 안양시"

# 최소주문금액 근거: 배민외식업광장 "업종별 평균 최소주문금액" (2024.02, 주문수 상위 20% 가게 기준)
#   https://ceo.baemin.com/guide/12416
# 우리 카테고리에 가장 가까운 배민 업종의 평균값. 범위는 평균을 1,000원 단위로 반올림한 값에서 -1,000 ~ +2,000원,
# 전체는 12,000 ~ 20,000원으로 자른다 (평균이 12,000원보다 낮은 업종은 12,000 ~ 14,000원)
MIN_ORDER_FLOOR, MIN_ORDER_CEIL, MIN_ORDER_STEP = 12000, 20000, 1000
BAEMIN_AVG_MIN_ORDER = {
    "치킨": 16317,          # 치킨
    "분식": 11536,          # 분식
    "돈까스·회": 12772,     # 돈까스·회·일식
    "찜·탕": 12882,         # 찜·탕·찌개
    "패스트푸드": 14214,    # 버거
    "한식": 9953,           # 백반·죽·국수
    "중식": 12432,          # 중식
    "족발·보쌈": 20524,     # 족발·보쌈
    "양식": 9603,           # 양식
    "피자": 15776,          # 피자
    "고기": 12980,          # 고기·구이
    "카페·디저트": 10138,   # 카페·디저트
    "도시락": 8356,         # 도시락
    "아시안": 12010,        # 아시안
}
DELIVERY_FEES = [0, 1000, 2000, 3000]
AMOUNT_SEED = SEED + 1      # 금액 전용 난수. 고객·점주·주문 난수 순서를 바꾸지 않게 따로 씀
ORDER_KEY_PREFIX = "seed-"

SURNAMES = list("김이박최정강조윤장임한오서신권황안송류홍")
GIVEN = ["민준", "서연", "도윤", "지우", "하준", "서윤", "시우", "하은", "지호", "지민",
         "예준", "수아", "유준", "지유", "준우", "채원", "현우", "다은", "지환", "승민"]
NICK_HEAD = ["배고픈", "맛집탐방", "야식왕", "치킨러버", "국밥충", "떡볶이", "혼밥", "단골",
             "주말미식가", "매운맛", "달달한", "든든한", "출출한", "새벽배달", "점심메이트", "동네"]
NICK_TAIL = ["곰", "고양이", "토끼", "펭귄", "다람쥐", "여우", "판다", "강아지", "햄찌", "부엉이"]


def insert_many(cur, sql, rows):
    for i in range(0, len(rows), BATCH):
        cur.executemany(sql, rows[i:i + BATCH])


def region(address):
    # "서울특별시 종로구 ..." → "서울특별시 종로구" (고객을 같은 동네 가게 리뷰에 붙이기 위한 묶음)
    return " ".join(address.split()[:2])


def read_visited():
    # review.csv 의 방문일. load_db.py 가 CSV 순서대로 넣었으므로 리뷰 id 순서와 같다
    with (HERE / "review.csv").open(encoding="utf-8-sig", newline="") as f:
        return [row["visited"] for row in csv.DictReader(f)]


def table_exists(cur, table):
    cur.execute("SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = %s",
                (table,))
    return cur.fetchone()[0] > 0


def seed_exists(cur):
    cur.execute("SELECT COUNT(*) FROM `user` WHERE login_id = 'test01'")
    return cur.fetchone()[0] > 0


def clear_seed(cur):
    """이 스크립트가 넣은 것과 시연 고객(test01·user0001~)이 앱에서 만든 주문을 되돌린다.
    앱에서 새로 가입한 고객·점주의 데이터는 건드리지 않는다."""
    seed_users = "SELECT user_id FROM `user` WHERE login_id = 'test01' OR login_id REGEXP '^user[0-9]{4}$'"
    seed_owners = "SELECT owner_id FROM owner WHERE login_id = 'owner01' OR login_id REGEXP '^owner[0-9]{4}$'"

    # 지울 주문: 시드 주문 + 시연 고객이 앱에서 직접 한 주문 (남겨 두면 고객 삭제가 외래키로 막힘)
    # orders 를 지우는 문장에서 orders 를 다시 읽을 수 없어서(MySQL) 주문 번호를 임시 테이블에 먼저 모은다
    cur.execute("CREATE TEMPORARY TABLE clear_order (order_id BIGINT PRIMARY KEY)")
    cur.execute(f"INSERT INTO clear_order SELECT order_id FROM orders "
                f"WHERE order_key LIKE '{ORDER_KEY_PREFIX}%' OR user_id IN ({seed_users})")
    cur.execute("SELECT COUNT(*) FROM clear_order c JOIN orders o ON o.order_id = c.order_id "
                f"WHERE o.order_key NOT LIKE '{ORDER_KEY_PREFIX}%'")
    app_orders = cur.fetchone()[0]

    cur.execute(f"UPDATE review SET user_id = NULL, order_id = NULL WHERE user_id IN ({seed_users})")
    cur.execute("UPDATE review SET order_id = NULL WHERE order_id IN (SELECT order_id FROM clear_order)")
    if table_exists(cur, "favorite_store"):   # V6 찜. 시연 계정으로 찜한 것도 같이 지움
        cur.execute(f"DELETE FROM favorite_store WHERE user_id IN ({seed_users})")
    if table_exists(cur, "payment"):          # V7 결제. 주문보다 먼저 지워야 함
        cur.execute("DELETE FROM payment WHERE order_id IN (SELECT order_id FROM clear_order)")
    cur.execute("DELETE FROM order_item WHERE order_id IN (SELECT order_id FROM clear_order)")
    cur.execute("DELETE FROM orders WHERE order_id IN (SELECT order_id FROM clear_order)")
    cur.execute("DROP TEMPORARY TABLE clear_order")
    if app_orders:
        print(f"  시연 고객이 앱에서 만든 주문 {app_orders:,}건도 같이 삭제")
    cur.execute(f"UPDATE store SET owner_id = NULL WHERE owner_id IN ({seed_owners})")
    cur.execute(f"DELETE FROM user_address WHERE user_id IN ({seed_users})")
    cur.execute(f"DELETE FROM `user` WHERE user_id IN (SELECT user_id FROM ({seed_users}) t)")
    cur.execute(f"DELETE FROM owner WHERE owner_id IN (SELECT owner_id FROM ({seed_owners}) t)")
    print("이전 시연 데이터 삭제 완료")


def make_people(rnd, count, used_phones, phone_start):
    """이름·전화번호 목록. 전화번호는 phone_start 부터 겹치지 않게."""
    people = []
    phone = phone_start
    for _ in range(count):
        while str(phone).zfill(11) in used_phones:
            phone += 1
        people.append((rnd.choice(SURNAMES) + rnd.choice(GIVEN), "0" + str(phone)))
        phone += 1
    return people


def make_nicknames(rnd, count, used):
    nicknames = []
    while len(nicknames) < count:
        nick = rnd.choice(NICK_HEAD) + rnd.choice(NICK_TAIL) + str(rnd.randint(1, 999))
        if nick not in used:
            used.add(nick)
            nicknames.append(nick)
    return nicknames


def seed_users(cur, rnd, stores, review_store_ids):
    cur.execute("SELECT phone FROM `user`")
    used_phones = {r[0] for r in cur.fetchall()}
    cur.execute("SELECT nickname FROM `user` WHERE nickname IS NOT NULL")
    used_nicks = {r[0] for r in cur.fetchall()}

    people = make_people(rnd, USER_COUNT + 1, used_phones, 1090000000)
    nicknames = make_nicknames(rnd, USER_COUNT + 1, used_nicks)
    login_ids = ["test01"] + [f"user{i:04d}" for i in range(1, USER_COUNT + 1)]
    nicknames[0] = "띱시연고객"

    rows = []
    for i in range(len(login_ids)):
        name, phone = people[i]
        rows.append((login_ids[i], phone, PASSWORD_HASH, name, nicknames[i]))
    insert_many(cur, "INSERT INTO `user` (login_id, phone, password_hash, name, nickname) "
                     "VALUES (%s, %s, %s, %s, %s)", rows)

    cur.execute("SELECT login_id, user_id FROM `user` WHERE login_id IN %s", (login_ids,))
    id_by_login = {r[0]: r[1] for r in cur.fetchall()}

    # 집 주소: 리뷰가 많은 가게 근처일수록 고객도 많이 살게 (리뷰의 가게를 하나 뽑아 그 근처로)
    demo_stores = [s for s in stores.values() if s["address"].startswith(DEMO_CITY)]
    addresses = []
    homes = {}
    for i, login_id in enumerate(login_ids):
        if i == 0:
            home = demo_stores[0]
        else:
            home = stores[rnd.choice(review_store_ids)]
        lat = home["lat"] + rnd.uniform(-0.004, 0.004)
        lng = home["lng"] + rnd.uniform(-0.004, 0.004)
        user_id = id_by_login[login_id]
        address = region(home["address"]) + " 시연로 " + str(rnd.randint(1, 300))
        detail = str(rnd.randint(101, 120)) + "동 " + str(rnd.randint(101, 1504)) + "호"
        addresses.append((user_id, "집", address, detail, round(lat, 7), round(lng, 7), True))
        homes[user_id] = {"region": region(home["address"]), "address": address, "detail": detail,
                          "lat": round(lat, 7), "lng": round(lng, 7)}
    insert_many(cur, "INSERT INTO user_address (user_id, label, address, address_detail, lat, lng, is_default) "
                     "VALUES (%s, %s, %s, %s, %s, %s, %s)", addresses)
    print(f"  고객 {len(rows):,}명, 주소 {len(addresses):,}개")
    return homes


def seed_owners(cur, rnd, stores, menu_count):
    cur.execute("SELECT phone FROM owner")
    used_phones = {r[0] for r in cur.fetchall()}
    people = make_people(rnd, OWNER_COUNT, used_phones, 1080000000)
    login_ids = ["owner01"] + [f"owner{i:04d}" for i in range(1, OWNER_COUNT)]
    rows = []
    for i in range(OWNER_COUNT):
        name, phone = people[i]
        rows.append((login_ids[i], phone, PASSWORD_HASH, name))
    insert_many(cur, "INSERT INTO owner (login_id, phone, password_hash, name) VALUES (%s, %s, %s, %s)", rows)
    cur.execute("SELECT login_id, owner_id FROM owner WHERE login_id IN %s", (login_ids,))
    id_by_login = {r[0]: r[1] for r in cur.fetchall()}

    # 점주가 아직 없는 가게만 나눠 준다
    free = sorted(s_id for s_id, s in stores.items() if s["owner_id"] is None)
    demo = [s_id for s_id in free if stores[s_id]["address"].startswith(DEMO_CITY)]
    others = [s_id for s_id in free if not stores[s_id]["address"].startswith(DEMO_CITY)]
    rnd.shuffle(others)

    # owner01: 안양 치킨집 중 가격 있는 메뉴가 있는 곳 3개
    chicken = [s_id for s_id in demo
               if ("치킨" in stores[s_id]["name"] or "통닭" in stores[s_id]["name"]) and menu_count.get(s_id, 0) > 0]
    owner01_stores = chicken[:3]
    demo = [s_id for s_id in demo if s_id not in owner01_stores]
    rnd.shuffle(demo)
    queue = demo + others          # 안양 가게부터 먼저 나눠서 안양은 전부 점주가 생김

    links = [(id_by_login["owner01"], s_id) for s_id in owner01_stores]
    for login_id in login_ids[1:]:
        for _ in range(rnd.randint(1, 3)):
            if queue:
                links.append((id_by_login[login_id], queue.pop(0)))
    left_demo = [s_id for s_id in queue if stores[s_id]["address"].startswith(DEMO_CITY)]
    for s_id in left_demo:         # 점주 수보다 안양 가게가 많으면 남은 안양 가게도 차례로 나눠 줌
        links.append((id_by_login[login_ids[1 + len(links) % (OWNER_COUNT - 1)]], s_id))
    insert_many(cur, "UPDATE store SET owner_id = %s WHERE store_id = %s", links)
    print(f"  점주 {len(rows):,}명, 가게 연결 {len(links):,}곳 (owner01: {owner01_stores})")


def seed_categories(cur):
    """카테고리 14개를 만들고(이미 있으면 그대로), 카테고리가 없는 가게에 하나씩 붙인다. 다시 돌려도 결과가 같다."""
    for order, name in enumerate(DISPLAY_ORDER, start=1):
        cur.execute("INSERT INTO store_category (category_name, sort_order) VALUES (%s, %s) "
                    "ON DUPLICATE KEY UPDATE sort_order = VALUES(sort_order)", (name, order))
    cur.execute("SELECT category_name, category_id FROM store_category")
    id_by_name = {r[0]: r[1] for r in cur.fetchall()}

    cur.execute("SELECT store_id, menu_name FROM menu WHERE is_deleted = FALSE")
    menu_names = {}
    for store_id, menu_name in cur.fetchall():
        menu_names.setdefault(store_id, []).append(menu_name)
    cur.execute("SELECT store_id, store_name FROM store WHERE category_id IS NULL")
    links = []
    for store_id, store_name in cur.fetchall():
        category, _ = classify(store_name, menu_names.get(store_id, []))
        links.append((id_by_name[category], store_id))
    insert_many(cur, "UPDATE store SET category_id = %s WHERE store_id = %s", links)
    print(f"  카테고리 {len(DISPLAY_ORDER)}개, 가게 연결 {len(links):,}곳")


def min_order_range(category):
    """카테고리의 최소주문금액 범위 (낮은 값, 높은 값). 1,000원 단위, 12,000 ~ 20,000원 안."""
    avg = BAEMIN_AVG_MIN_ORDER.get(category, MIN_ORDER_FLOOR)
    base = round(avg / MIN_ORDER_STEP) * MIN_ORDER_STEP
    base = min(max(base, MIN_ORDER_FLOOR), MIN_ORDER_CEIL)
    low = max(MIN_ORDER_FLOOR, base - MIN_ORDER_STEP)
    high = min(MIN_ORDER_CEIL, base + 2 * MIN_ORDER_STEP)
    return low, high


def seed_amounts(cur, stores):
    """점주가 없는 가게(수집 가게)에 최소주문금액·배달팁을 정한다. 고정 시드라 다시 돌려도 같은 값.
    앱에서 가입한 점주의 가게(이미 owner_id 가 있는 가게)는 점주가 정한 값이라 그대로 둔다."""
    rnd = random.Random(AMOUNT_SEED)
    cur.execute("SELECT s.store_id, c.category_name FROM store s "
                "LEFT JOIN store_category c ON c.category_id = s.category_id ORDER BY s.store_id")
    rows = []
    for store_id, category in cur.fetchall():
        low, high = min_order_range(category)
        min_order = rnd.randrange(low, high + 1, MIN_ORDER_STEP)
        fee = rnd.choice(DELIVERY_FEES)
        if stores[store_id]["owner_id"] is not None:
            continue                # 난수는 똑같이 뽑고 건너뛰어서 다른 가게 값이 바뀌지 않게
        stores[store_id]["delivery_fee"] = fee    # 시드 주문의 배달팁도 이 값으로
        rows.append((min_order, fee, store_id))
    insert_many(cur, "UPDATE store SET min_order_amount = %s, delivery_fee = %s WHERE store_id = %s", rows)
    print(f"  최소주문금액·배달팁 {len(rows):,}곳 (점주 있는 가게 {len(stores) - len(rows):,}곳은 그대로)")


def seed_orders_and_reviews(cur, rnd, stores, homes, menus, visited):
    cur.execute("SELECT review_id, store_id FROM review WHERE user_id IS NULL AND order_id IS NULL ORDER BY review_id")
    reviews = cur.fetchall()
    if len(reviews) != len(visited):
        sys.exit(f"수집 리뷰 수({len(reviews):,})가 review.csv({len(visited):,})와 다릅니다. "
                 "load_db.py --replace 로 처음부터 넣은 뒤 다시 실행하세요.")

    users_by_region = {}
    for user_id, home in homes.items():
        users_by_region.setdefault(home["region"], []).append(user_id)
    all_users = sorted(homes)

    orders, items, review_rows = [], [], []
    for (review_id, store_id), day in zip(reviews, visited):
        store = stores[store_id]
        candidates = users_by_region.get(region(store["address"]), all_users)
        user_id = rnd.choice(candidates)
        home = homes[user_id]

        ordered_at = datetime.strptime(day, "%Y-%m-%d") + timedelta(minutes=rnd.randint(11 * 60, 21 * 60))
        accepted_at = ordered_at + timedelta(minutes=rnd.randint(1, 5))
        cooked_at = accepted_at + timedelta(minutes=rnd.randint(10, 30))
        completed_at = cooked_at + timedelta(minutes=rnd.randint(10, 30))
        reviewed_at = completed_at + timedelta(minutes=rnd.randint(10, 180))

        store_menus = menus.get(store_id)
        order_key = None
        if store_menus:
            order_key = ORDER_KEY_PREFIX + str(review_id)
            picked = rnd.sample(store_menus, min(len(store_menus), rnd.randint(1, 3)))
            menu_amount = 0
            for menu_id, menu_name, price in picked:
                quantity = 2 if rnd.random() < 0.15 else 1
                menu_amount += price * quantity
                items.append((order_key, menu_id, menu_name, price, quantity, ordered_at))
            fee = store["delivery_fee"]
            orders.append((order_key, store_id, user_id, "DELIVERED", menu_amount, fee, menu_amount + fee,
                           home["address"], home["detail"], home["lat"], home["lng"],
                           ordered_at, completed_at, accepted_at, cooked_at, completed_at))
        review_rows.append((review_id, user_id, order_key, reviewed_at))

    insert_many(cur, "INSERT INTO orders (order_key, store_id, user_id, status, menu_amount, delivery_fee, total_price, "
                     "delivery_address, delivery_address_detail, delivery_lat, delivery_lng, "
                     "created_at, updated_at, accepted_at, cooked_at, completed_at) "
                     "VALUES (%s, %s, %s, %s, %s, %s, %s, %s, %s, %s, %s, %s, %s, %s, %s, %s)", orders)

    # 주문 id 는 DB가 정하므로 order_key 로 찾아 붙인다 (임시 테이블 + JOIN 으로 한 번에)
    cur.execute("CREATE TEMPORARY TABLE seed_item (order_key VARCHAR(64), menu_id BIGINT, menu_name VARCHAR(100), "
                "unit_price INT, quantity INT, created_at DATETIME)")
    insert_many(cur, "INSERT INTO seed_item VALUES (%s, %s, %s, %s, %s, %s)", items)
    cur.execute("INSERT INTO order_item (order_id, menu_id, menu_name, unit_price, quantity, created_at, updated_at) "
                "SELECT o.order_id, s.menu_id, s.menu_name, s.unit_price, s.quantity, s.created_at, s.created_at "
                "FROM seed_item s JOIN orders o ON o.order_key = s.order_key")

    cur.execute("CREATE TEMPORARY TABLE seed_review (review_id BIGINT PRIMARY KEY, user_id BIGINT, "
                "order_key VARCHAR(64), created_at DATETIME)")
    insert_many(cur, "INSERT INTO seed_review VALUES (%s, %s, %s, %s)", review_rows)
    cur.execute("UPDATE review r JOIN seed_review s ON s.review_id = r.review_id "
                "LEFT JOIN orders o ON o.order_key = s.order_key "
                "SET r.user_id = s.user_id, r.order_id = o.order_id, r.created_at = s.created_at, "
                "r.updated_at = s.created_at")
    print(f"  주문 {len(orders):,}건, 주문 메뉴 {len(items):,}개, 리뷰 연결 {len(review_rows):,}개")


def main():
    ap = argparse.ArgumentParser(description="시연용 고객·점주·주문 데이터 채우기 (load_db.py 다음에 실행)")
    ap.add_argument("--host", default="localhost")
    ap.add_argument("--port", type=int, default=3307)
    ap.add_argument("--user", default="ddip")
    ap.add_argument("--password", default="ddip")
    ap.add_argument("--database", default="ddip")
    ap.add_argument("--replace", action="store_true", help="이 스크립트가 넣은 데이터를 지우고 다시 넣기")
    a = ap.parse_args()
    if not re.fullmatch(r"\w+", a.database):
        sys.exit("데이터베이스 이름은 영문·숫자·_ 만 쓸 수 있습니다.")

    conn = pymysql.connect(host=a.host, port=a.port, user=a.user, password=a.password,
                           database=a.database, charset="utf8mb4", autocommit=False)
    cur = conn.cursor()
    cur.execute("SELECT COUNT(*) FROM review")
    if cur.fetchone()[0] == 0:
        sys.exit("리뷰가 없습니다. load_db.py 를 먼저 실행하세요.")

    try:
        if seed_exists(cur):
            if not a.replace:
                sys.exit("이미 시연 데이터가 있습니다. 지우고 다시 넣으려면 --replace 를 붙이세요.")
            clear_seed(cur)

        rnd = random.Random(SEED)
        cur.execute("SELECT store_id, store_name, address, lat, lng, delivery_fee, owner_id FROM store")
        stores = {r[0]: {"name": r[1], "address": r[2], "lat": float(r[3]), "lng": float(r[4]),
                         "delivery_fee": r[5], "owner_id": r[6]} for r in cur.fetchall()}
        cur.execute("SELECT store_id, menu_id, menu_name, price FROM menu "
                    "WHERE price IS NOT NULL AND is_deleted = FALSE ORDER BY menu_id")
        menus = {}
        for store_id, menu_id, menu_name, price in cur.fetchall():
            menus.setdefault(store_id, []).append((menu_id, menu_name, price))
        menu_count = {store_id: len(m) for store_id, m in menus.items()}
        cur.execute("SELECT store_id FROM review WHERE user_id IS NULL ORDER BY review_id")
        review_store_ids = [r[0] for r in cur.fetchall()]

        print("시연 데이터 넣는 중...")
        seed_categories(cur)
        seed_amounts(cur, stores)       # 점주 연결 전에: owner_id 가 비어 있는 수집 가게만
        homes = seed_users(cur, rnd, stores, review_store_ids)
        seed_owners(cur, rnd, stores, menu_count)
        seed_orders_and_reviews(cur, rnd, stores, homes, menus, read_visited())
        conn.commit()
    except BaseException:
        conn.rollback()
        raise

    cur.execute("SELECT COUNT(*) FROM review WHERE user_id IS NULL")
    print(f"확인 작성자 없는 리뷰: {cur.fetchone()[0]:,}개 (0이면 OK)")
    cur.execute("SELECT COUNT(*) FROM store WHERE category_id IS NULL")
    print(f"확인 카테고리 없는 가게: {cur.fetchone()[0]:,}곳 (0이면 OK)")
    cur.execute("SELECT c.category_name, MIN(s.min_order_amount), MAX(s.min_order_amount), "
                "ROUND(AVG(s.min_order_amount)), ROUND(AVG(s.delivery_fee)) FROM store s "
                "JOIN store_category c ON c.category_id = s.category_id GROUP BY c.category_name, c.sort_order "
                "ORDER BY c.sort_order")
    print("확인 카테고리별 최소주문금액(최소~최대, 평균) · 평균 배달팁")
    for name, low, high, avg, fee in cur.fetchall():
        print(f"    {name:<6} {low:>6,} ~ {high:>6,}원 (평균 {int(avg):,}원) · 배달팁 평균 {int(fee):,}원")
    cur.execute("SELECT COUNT(*) FROM store WHERE owner_id IS NULL AND address LIKE %s", (DEMO_CITY + "%",))
    print(f"확인 점주 없는 안양 가게: {cur.fetchone()[0]:,}곳 (0이면 OK)")
    print("로그인: 고객 test01 / 점주 owner01, 비밀번호 test1234!")
    conn.close()


if __name__ == "__main__":
    main()
