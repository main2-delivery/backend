"""
이탈 예측 학습용 가짜 고객 행동 로그 채우기 (#69)

seed_demo.py 다음에 한 번 실행한다. AOP(@UserActivity)가 남기는 것과 같은 테이블·같은 형식(user_activity_log)으로 넣어서,
나중에 실제 로그가 쌓여도 학습 코드는 그대로 쓴다.
    python seed_activity.py                     # 기본: 오늘까지 최근 90일, localhost:3307, DB ddip, 계정 ddip/ddip
    python seed_activity.py --days 120          # 기간 늘리기
    python seed_activity.py --replace           # 시드 고객(test01, user0001~)의 행동 로그를 지우고 다시 넣기
    python seed_activity.py --personas-out personas.csv   # 확인용: 고객별 성향을 파일로 (DB에는 안 넣음)

고객마다 성향(페르소나)을 하나 정해 하루하루 행동을 만든다 (고정 시드 → 모든 PC에서 같은 데이터)
    LOYAL     35%  꾸준히 방문·주문, 단골 가게 위주
    CHURNING  25%  처음엔 활발 → 점점 뜸해지고 불만 경험(추적 화면 반복, 거절, 결제 실패)이 늘어남
                   → 알림 끄기·주소 변경 → 이탈일 이후 주문 없음 (이탈일은 기간 끝에서 30일보다 앞)
    BROWSER   20%  자주 둘러보고 검색은 많은데 주문은 드묾
    COUPON    15%  쿠폰 받는 요일에 몰려서 주문
    DORMANT    5%  처음 며칠만 쓰고 끊김

성향은 테이블에 저장하지 않는다 (정답이 행동으로만 드러나야 학습 의미가 있음)
이탈 라벨은 학습 때 행동에서 계산한다. 예: "기간 마지막 30일 동안 ORDER_CREATE 없음 = 이탈"

주의: --replace 는 시드 고객의 행동 로그를 "전부" 지운다 (로컬에서 test01로 눌러 본 실제 로그 포함)
"""

import argparse
import csv
import math
import random
import re
import sys
from datetime import datetime, timedelta

try:
    import pymysql
except ImportError:
    sys.exit("pymysql 이 필요합니다:  pip install pymysql")

SEED = 20261221
BATCH = 5000
NEAR_KM = 3.0                        # 집에서 이 거리 안의 가게만 둘러봄 (배달 가능 범위 근사)
CELL_DEG = 0.03                      # 근처 가게 찾기용 격자 크기 (약 3km)

PERSONAS = [("LOYAL", 0.35), ("CHURNING", 0.25), ("BROWSER", 0.20), ("COUPON", 0.15), ("DORMANT", 0.05)]
SEARCH_WORDS = ["치킨", "떡볶이", "피자", "짜장면", "족발", "국밥", "햄버거", "초밥", "마라탕", "돈까스",
                "김밥", "커피", "냉면", "찜닭", "파스타", "샐러드", "보쌈", "곱창", "쌀국수", "도시락"]
SORTS = ["DEFAULT", "DISTANCE", "RATING", "DELIVERY_FEE"]
MEAL_HOURS = [(11, 13, 0.45), (17, 21, 0.45), (21, 24, 0.10)]   # (시작, 끝, 비율)
NOTIFICATION_OFF = ['{"marketingPush":false}', '{"orderPush":false}', '{"marketingPush":false,"nightPush":false}']
PAYMENT_ERRORS = ["PAYMENT_CONFIRM_FAILED", "PAYMENT_AMOUNT_MISMATCH", "PAYMENT_TIMEOUT"]


# ---------- 준비 ----------

def pick_persona(rnd):
    roll = rnd.random()
    acc = 0.0
    for name, ratio in PERSONAS:
        acc += ratio
        if roll < acc:
            return name
    return PERSONAS[-1][0]


def km(lat1, lng1, lat2, lng2):
    r = 6371.0
    p1 = math.radians(lat1)
    p2 = math.radians(lat2)
    dp = math.radians(lat2 - lat1)
    dl = math.radians(lng2 - lng1)
    a = math.sin(dp / 2) ** 2 + math.cos(p1) * math.cos(p2) * math.sin(dl / 2) ** 2
    return 2 * r * math.asin(math.sqrt(a))


def build_grid(stores):
    grid = {}
    for store_id, s in stores.items():
        key = (int(s["lat"] / CELL_DEG), int(s["lng"] / CELL_DEG))
        grid.setdefault(key, []).append(store_id)
    return grid


def near_stores(grid, stores, lat, lng):
    ci, cj = int(lat / CELL_DEG), int(lng / CELL_DEG)
    found = []
    for di in (-1, 0, 1):
        for dj in (-1, 0, 1):
            for store_id in grid.get((ci + di, cj + dj), []):
                s = stores[store_id]
                if km(lat, lng, s["lat"], s["lng"]) <= NEAR_KM:
                    found.append(store_id)
    return found


# ---------- 하루 행동 만들기 ----------

class UserSim:
    """고객 한 명의 기간 전체 행동을 만든다. 결과는 (user_id, type, target_id, detail, occurred_at) 목록"""

    def __init__(self, rnd, user_id, persona, start, days, now, candidates, favorites, menus, stores, address_id):
        self.rnd = rnd
        self.user_id = user_id
        self.persona = persona
        self.start = start
        self.days = days
        self.now = now
        self.candidates = candidates
        self.favorites = favorites
        self.menus = menus
        self.stores = stores
        self.address_id = address_id
        self.rows = []
        # 이탈 고객: 이탈일은 기간의 25% ~ (끝 - 35일) 사이 → 마지막 30일 이상 주문 없음
        self.churn_day = rnd.randint(int(days * 0.25), max(int(days * 0.25) + 1, days - 35)) if persona == "CHURNING" else None
        self.coupon_weekday = rnd.randint(0, 6)
        self.notification_off_done = False
        self.address_changed = False

    def add(self, when, activity_type, target_id=None, detail=None):
        if when < self.now:
            self.rows.append((self.user_id, activity_type, target_id, detail, when))

    def progress(self, day):
        # 이탈 고객이 이탈일에 얼마나 가까운지 0 ~ 1
        if self.churn_day is None:
            return 0.0
        return min(1.0, day / max(1, self.churn_day))

    def visit_probability(self, day, date):
        p = self.persona
        if p == "LOYAL":
            return 0.50
        if p == "BROWSER":
            return 0.60
        if p == "COUPON":
            return 0.85 if date.weekday() == self.coupon_weekday else 0.08
        if p == "DORMANT":
            return 0.50 if day < 7 else 0.0
        # CHURNING: 점점 줄다가 이탈일 이후엔 가끔 둘러보기만
        if day >= self.churn_day:
            return 0.02
        return 0.60 * (1.0 - 0.75 * self.progress(day))

    def order_probability(self, day, date):
        p = self.persona
        if p == "LOYAL":
            return 0.45
        if p == "BROWSER":
            return 0.06
        if p == "COUPON":
            return 0.70 if date.weekday() == self.coupon_weekday else 0.10
        if p == "DORMANT":
            return 0.30
        if day >= self.churn_day:
            return 0.0
        return 0.40 * (1.0 - 0.5 * self.progress(day))

    def session_start(self, date):
        roll = self.rnd.random()
        acc = 0.0
        for start_h, end_h, ratio in MEAL_HOURS:
            acc += ratio
            if roll < acc:
                minute = self.rnd.randint(start_h * 60, end_h * 60 - 1)
                return date + timedelta(minutes=minute, seconds=self.rnd.randint(0, 59))
        return date + timedelta(hours=19)

    def pick_store(self):
        if self.favorites and self.rnd.random() < (0.7 if self.persona == "LOYAL" else 0.35):
            return self.rnd.choice(self.favorites)
        return self.rnd.choice(self.candidates)

    def step(self, t, low=8, high=90):
        return t + timedelta(seconds=self.rnd.randint(low, high))

    def run(self):
        for day in range(self.days):
            date = self.start + timedelta(days=day)
            if self.rnd.random() < self.visit_probability(day, date):
                self.session(day, date)
            self.signals(day, date)
        return self.rows

    def session(self, day, date):
        rnd = self.rnd
        t = self.session_start(date)
        self.add(t, "APP_OPEN")

        # 쿠폰
        if self.persona == "COUPON" and date.weekday() == self.coupon_weekday and rnd.random() < 0.9:
            t = self.step(t)
            self.add(t, "COUPON_ISSUE", rnd.randint(1, 20))
        elif rnd.random() < 0.03:
            t = self.step(t)
            self.add(t, "COUPON_ISSUE", rnd.randint(1, 20))

        # 둘러보기
        t = self.step(t)
        store = self.pick_store()
        self.add(t, "STORE_LIST_VIEW", self.stores[store]["category_id"], rnd.choice(SORTS))
        if rnd.random() < (0.7 if self.persona == "BROWSER" else 0.3):
            t = self.step(t)
            self.add(t, "SEARCH", None, rnd.choice(SEARCH_WORDS))
        views = rnd.randint(2, 6) if self.persona == "BROWSER" else rnd.randint(1, 3)
        for _ in range(views):
            store = self.pick_store()
            t = self.step(t, 15, 120)
            self.add(t, "STORE_VIEW", store)
            if rnd.random() < 0.4:
                t = self.step(t, 10, 60)
                self.add(t, "REVIEW_LIST_VIEW", store)
            if rnd.random() < 0.03:
                t = self.step(t, 3, 10)
                self.add(t, "FAVORITE_ADD", store)
                if store not in self.favorites:
                    self.favorites.append(store)

        # 주문
        menus = self.menus.get(store, [])
        if not menus:
            return
        if rnd.random() < self.order_probability(day, date):
            self.order(day, date, t, store, menus)
        elif rnd.random() < 0.25:
            # 담고 안 삼
            t = self.step(t)
            self.add(t, "CART_ADD", rnd.choice(menus))
            if rnd.random() < 0.5:
                t = self.step(t)
                self.add(t, "CART_CLEAR")

    def order(self, day, date, t, store, menus):
        rnd = self.rnd
        pr = self.progress(day)
        for _ in range(rnd.randint(1, 3)):
            t = self.step(t, 5, 40)
            self.add(t, "CART_ADD", rnd.choice(menus))
        t = self.step(t, 20, 120)
        self.add(t, "ORDER_CREATE")

        # 결제 실패 (이탈 고객일수록 자주)
        fail = 0.02 + (0.10 * pr if self.persona == "CHURNING" else 0.0)
        if rnd.random() < fail:
            t = self.step(t, 5, 30)
            self.add(t, "PAYMENT_FAIL", None, rnd.choice(PAYMENT_ERRORS))
            return

        # 접수 전 취소 (= 결제 취소·환불)
        if rnd.random() < 0.03:
            t = self.step(t, 30, 180)
            self.add(t, "ORDER_CANCEL")
            return

        # 업주 거절
        reject = 0.03 + (0.15 * pr if self.persona == "CHURNING" else 0.0)
        if rnd.random() < reject:
            t = t + timedelta(minutes=rnd.randint(1, 6))
            self.add(t, "ORDER_REJECTED", None, None)
            return

        # 추적 화면: 보통 1~2번, 불만(늦음)이면 3~7번
        late = 0.10 + (0.45 * pr if self.persona == "CHURNING" else 0.0)
        count = rnd.randint(3, 7) if rnd.random() < late else rnd.randint(1, 2)
        tt = t
        for _ in range(count):
            tt = tt + timedelta(minutes=rnd.randint(3, 12))
            self.add(tt, "TRACKING_VIEW")

        # 다음 날 리뷰
        if rnd.random() < (0.35 if self.persona == "LOYAL" else 0.2):
            review_at = date + timedelta(days=1, hours=rnd.randint(9, 22), minutes=rnd.randint(0, 59))
            if review_at < self.start + timedelta(days=self.days):
                self.add(review_at, "REVIEW_WRITE")

    def signals(self, day, date):
        # 이탈 직전 신호: 알림 끄기, 주소 변경
        rnd = self.rnd
        if self.persona == "CHURNING":
            pr = self.progress(day)
            if not self.notification_off_done and 0.7 <= pr and rnd.random() < 0.08:
                self.notification_off_done = True
                self.add(self.session_start(date), "NOTIFICATION_SETTING_CHANGE", None, rnd.choice(NOTIFICATION_OFF))
            if not self.address_changed and 0.6 <= pr and rnd.random() < 0.02:
                self.address_changed = True
                self.add(self.session_start(date), "ADDRESS_UPDATE", self.address_id)
        elif rnd.random() < 0.0005:
            self.add(self.session_start(date), "NOTIFICATION_SETTING_CHANGE", None, rnd.choice(NOTIFICATION_OFF))


# ---------- DB ----------

def insert_rows(cur, rows):
    sql = ("INSERT INTO user_activity_log (user_id, activity_type, target_id, detail, occurred_at) "
           "VALUES (%s, %s, %s, %s, %s)")
    for i in range(0, len(rows), BATCH):
        cur.executemany(sql, rows[i:i + BATCH])


def main():
    ap = argparse.ArgumentParser(description="이탈 예측 학습용 가짜 행동 로그 (seed_demo.py 다음에 실행)")
    ap.add_argument("--host", default="localhost")
    ap.add_argument("--port", type=int, default=3307)
    ap.add_argument("--user", default="ddip")
    ap.add_argument("--password", default="ddip")
    ap.add_argument("--database", default="ddip")
    ap.add_argument("--days", type=int, default=90, help="오늘까지 며칠치 (기본 90, 최소 60)")
    ap.add_argument("--replace", action="store_true", help="시드 고객의 행동 로그를 전부 지우고 다시 넣기")
    ap.add_argument("--personas-out", help="확인용: 고객별 성향·이탈일을 CSV로 저장 (DB에는 안 넣음)")
    a = ap.parse_args()
    if not re.fullmatch(r"\w+", a.database):
        sys.exit("데이터베이스 이름은 영문·숫자·_ 만 쓸 수 있습니다.")
    if a.days < 60:
        sys.exit("--days 는 60 이상 (이탈 판정에 마지막 30일 + 활동 기간이 필요)")

    conn = pymysql.connect(host=a.host, port=a.port, user=a.user, password=a.password,
                           database=a.database, charset="utf8mb4", autocommit=False)
    cur = conn.cursor()
    try:
        seed_users = "SELECT user_id FROM `user` WHERE login_id = 'test01' OR login_id REGEXP '^user[0-9]{4}$'"
        cur.execute(seed_users)
        user_ids = sorted(r[0] for r in cur.fetchall())
        if not user_ids:
            sys.exit("시드 고객이 없습니다. seed_demo.py 를 먼저 실행하세요.")

        cur.execute(f"SELECT COUNT(*) FROM user_activity_log WHERE user_id IN ({seed_users})")
        if cur.fetchone()[0] > 0:
            if not a.replace:
                sys.exit("이미 시드 고객의 행동 로그가 있습니다. 지우고 다시 넣으려면 --replace 를 붙이세요.")
            cur.execute(f"DELETE FROM user_activity_log WHERE user_id IN ({seed_users})")
            print(f"  기존 행동 로그 {cur.rowcount:,}건 삭제")

        cur.execute("SELECT store_id, lat, lng, category_id FROM store")
        stores = {r[0]: {"lat": float(r[1]), "lng": float(r[2]), "category_id": r[3]} for r in cur.fetchall()}
        cur.execute("SELECT store_id, menu_id FROM menu WHERE price IS NOT NULL AND is_deleted = FALSE")
        menus = {}
        for store_id, menu_id in cur.fetchall():
            menus.setdefault(store_id, []).append(menu_id)
        cur.execute(f"SELECT user_id, address_id, lat, lng FROM user_address "
                    f"WHERE is_default = TRUE AND user_id IN ({seed_users})")
        homes = {r[0]: (r[1], float(r[2]), float(r[3])) for r in cur.fetchall()}
        cur.execute(f"SELECT user_id, store_id, COUNT(*) FROM orders WHERE user_id IN ({seed_users}) "
                    f"GROUP BY user_id, store_id")
        ordered = {}
        for user_id, store_id, count in cur.fetchall():
            ordered.setdefault(user_id, []).append((count, store_id))

        rnd = random.Random(SEED)
        grid = build_grid(stores)
        now = datetime.now()
        start = (now - timedelta(days=a.days)).replace(hour=0, minute=0, second=0, microsecond=0)

        print(f"행동 로그 만드는 중... 고객 {len(user_ids):,}명, {start:%Y-%m-%d} ~ {now:%Y-%m-%d} ({a.days}일)")
        personas = []
        total = 0
        counts = {}
        for n, user_id in enumerate(user_ids, start=1):
            home = homes.get(user_id)
            if home is None:
                continue
            address_id, lat, lng = home
            candidates = near_stores(grid, stores, lat, lng)
            if not candidates:
                continue
            # 단골 후보: 예전에 많이 시킨 가게 위주 + 근처 가게 몇 곳
            past = [store_id for _, store_id in sorted(ordered.get(user_id, []), reverse=True)]
            favorites = [s for s in past if s in stores][:3]
            while len(favorites) < 3 and len(favorites) < len(candidates):
                pick = rnd.choice(candidates)
                if pick not in favorites:
                    favorites.append(pick)

            persona = pick_persona(rnd)
            sim = UserSim(random.Random(SEED * 31 + user_id), user_id, persona, start, a.days, now,
                          candidates, favorites, menus, stores, address_id)
            rows = sim.run()
            insert_rows(cur, rows)
            total += len(rows)
            counts[persona] = counts.get(persona, 0) + 1
            personas.append((user_id, persona, sim.churn_day if sim.churn_day is not None else "", len(rows)))
            if n % 500 == 0:
                conn.commit()
                print(f"  {n:,}명 ... {total:,}건")

        conn.commit()
        print(f"완료: 행동 로그 {total:,}건")
        for name, _ in PERSONAS:
            print(f"  {name:9s} {counts.get(name, 0):,}명")

        if a.personas_out:
            with open(a.personas_out, "w", newline="", encoding="utf-8") as f:
                w = csv.writer(f)
                w.writerow(["user_id", "persona", "churn_day", "rows"])
                w.writerows(personas)
            print(f"  성향 파일: {a.personas_out} (Git에 올리지 말 것)")
    except Exception:
        conn.rollback()
        raise
    finally:
        conn.close()


if __name__ == "__main__":
    main()
