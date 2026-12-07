package com.main2.delivery.core.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

// 가게 임시 휴무 (V11, DUDU-98). 휴무를 잡을 때만 한 줄, 지나간 휴무는 기록으로 남긴다
// "지금 휴무 중"은 저장하지 않고 조회할 때 start_at <= 지금 < end_at 으로 계산 → 끝나면 저절로 풀림
// store.status(영업중·준비중 등)는 건드리지 않는다. 휴무 기간이면 status 와 상관없이 주문 불가
@Entity
@Table(name = "store_closure")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StoreClosureEntity extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "closure_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "store_id", nullable = false)
    private StoreEntity store;

    @Column(name = "start_at", nullable = false)
    private LocalDateTime startAt;

    @Setter   // 휴무 중 해제할 때 지금 시각으로 바꾼다 (기록은 남김)
    @Column(name = "end_at", nullable = false)
    private LocalDateTime endAt;

    @Column(nullable = false, length = 200)
    private String reason;            // 고객에게 보여 줄 사유

    @Builder
    private StoreClosureEntity(StoreEntity store, LocalDateTime startAt, LocalDateTime endAt, String reason) {
        this.store = store;
        this.startAt = startAt;
        this.endAt = endAt;
        this.reason = reason;
    }

    // 지금 휴무 중인지: 시작 <= now < 끝
    public boolean isActiveAt(LocalDateTime now) {
        return !startAt.isAfter(now) && endAt.isAfter(now);
    }

    // 이미 끝났는지: 끝 <= now
    public boolean hasEndedAt(LocalDateTime now) {
        return !endAt.isAfter(now);
    }
}
