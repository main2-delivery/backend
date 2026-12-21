package com.main2.delivery.core.entity;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 타임딜 (DUDU-113). 수량은 Redis가 세고, DB는 기준값
@Entity
@Table(name = "time_deal")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TimeDealEntity extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "deal_id")
    private Long id;

    @Column(name = "brand_keyword", nullable = false, length = 50)
    private String brandKeyword;

    @Column(name = "menu_keyword", nullable = false, length = 100)
    private String menuKeyword;

    @Column(name = "discount_percent", nullable = false)
    private int discountPercent;

    @Column(name = "total_quantity", nullable = false)
    private int totalQuantity;

    @Column(name = "starts_at", nullable = false)
    private LocalDateTime startsAt;

    @Column(name = "ends_at", nullable = false)
    private LocalDateTime endsAt;

    @Builder
    private TimeDealEntity(String brandKeyword, String menuKeyword, int discountPercent,
                           int totalQuantity, LocalDateTime startsAt, LocalDateTime endsAt) {
        this.brandKeyword = brandKeyword;
        this.menuKeyword = menuKeyword;
        this.discountPercent = discountPercent;
        this.totalQuantity = totalQuantity;
        this.startsAt = startsAt;
        this.endsAt = endsAt;
    }

    // 지금 진행 중인지
    public boolean isOpen(LocalDateTime now) {
        return !now.isBefore(startsAt) && now.isBefore(endsAt);
    }

    // 이 타임딜 브랜드 가게인지 (가게 이름에 브랜드가 들어 있으면 됨: "BBQ치킨 ○○점" ⊃ "BBQ")
    public boolean matchesStore(StoreEntity store) {
        return normalize(store.getStoreName()).contains(normalize(brandKeyword));
    }

    // 이 타임딜 대상 메뉴인지
    // DUDU-113 수정: 포함 → 같음. "황금올리브"가 "황금올리브치킨™양념"까지 잡던 문제 (다른 메뉴인데 같이 반값)
    // 공백·기호(™ 등)는 빼고 비교 → 키워드 "황금올리브치킨" = 메뉴 "황금올리브치킨™"
    public boolean matchesMenu(MenuEntity menu) {
        return normalize(menu.getMenuName()).equals(normalize(menuKeyword));
    }

    // 1개 할인액 (10원 단위 버림)
    public int discountOf(Integer price) {
        if (price == null) {
            return 0;
        }
        int amount = price * discountPercent / 100;
        return amount / 10 * 10;
    }

    // 비교용 이름: 한글·영문·숫자만 남기고 대문자로 (공백·™·괄호 등 제거)
    private String normalize(String value) {
        if (value == null) {
            return "";
        }
        return value.replaceAll("[^0-9A-Za-z가-힣]", "").toUpperCase();
    }
}