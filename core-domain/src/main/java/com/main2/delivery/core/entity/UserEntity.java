package com.main2.delivery.core.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

import org.hibernate.annotations.DynamicInsert;

/** 개인 회원 (고객 앱) */
@Entity
@DynamicInsert   // null 인 필드는 INSERT 에서 빼서 DB 기본값이 들어가게 함 (status)
@Table(name = "`user`")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class UserEntity extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "user_id")
    private Long id;

    @Column(name = "login_id", nullable = false, unique = true, length = 50)
    private String loginId;        // 로그인 ID (가입 후 변경 불가라 @Setter 없음)

    @Column(nullable = false, length = 20)
    private String phone;          // 중복 가입 방지용. 숫자만

    @Setter
    @Column(name = "password_hash", nullable = false, length = 255)
    private String passwordHash;

    @Setter
    @Column(nullable = false, length = 50)
    private String name;

    @Setter
    @Column(length = 50)
    private String nickname;       // 리뷰 표시명

    @Setter
    @Column(name = "profile_emoji", length = 16)
    private String profileEmoji;   // 프로필 이모지 (null 이면 앱 기본)

    // ── 알림 수신 설정 (V17) ──
    // 값을 꼭 DB 기본값과 같게 초기화: @DynamicInsert 는 null 만 빼고 넣는데 boolean 은 null 이 안 돼서 이 값이 그대로 INSERT 됨
    @Column(name = "order_push", nullable = false)
    private boolean orderPush = true;          // 주문·배달현황

    @Column(name = "review_push", nullable = false)
    private boolean reviewPush = true;         // 리뷰 작성 요청

    @Column(name = "marketing_push", nullable = false)
    private boolean marketingPush = false;     // 혜택(광고성) 동의

    @Column(name = "marketing_push_at")
    private LocalDateTime marketingPushAt;     // 동의·철회 시각 (2년 재확인용)

    @Column(name = "night_push", nullable = false)
    private boolean nightPush = false;         // 야간(21~08시) 혜택 동의

    @Column(name = "night_push_at")
    private LocalDateTime nightPushAt;

    @Setter
    @Column(nullable = false, length = 20)
    private String status;         // ACTIVE / WITHDRAWN (기본값 ACTIVE 는 DB 가 넣음)

    // 생성은 빌더로만 (UserEntity.builder()...build()). status 는 넣지 않음 → DB 기본값 ACTIVE
    @Builder
    private UserEntity(
            String loginId,
            String phone,
            String passwordHash,
            String name,
            String nickname
    ) {
        this.loginId = loginId;
        this.phone = phone;
        this.passwordHash = passwordHash;
        this.name = name;
        this.nickname = nickname;
    }

    // 서비스 알림 (null 이면 그대로 둠)
    public void changeServicePush(Boolean orderPush, Boolean reviewPush) {
        if (orderPush != null) this.orderPush = orderPush;
        if (reviewPush != null) this.reviewPush = reviewPush;
    }

    // 혜택 알림 동의·철회. 값이 바뀔 때만 시각 기록. 철회하면 야간 동의도 같이 철회
    public void changeMarketingPush(boolean agree, LocalDateTime now) {
        if (this.marketingPush != agree) {
            this.marketingPush = agree;
            this.marketingPushAt = now;
        }
        if (!agree) {
            changeNightPush(false, now);
        }
    }

    // 야간 혜택 동의·철회. 혜택 동의가 먼저인지는 서비스에서 확인
    public void changeNightPush(boolean agree, LocalDateTime now) {
        if (this.nightPush != agree) {
            this.nightPush = agree;
            this.nightPushAt = now;
        }
    }
}
