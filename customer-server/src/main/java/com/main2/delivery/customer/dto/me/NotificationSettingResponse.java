package com.main2.delivery.customer.dto.me;

import java.time.LocalDateTime;

import com.main2.delivery.core.entity.UserEntity;

import lombok.Getter;

// 알림 수신 설정. 동의/철회 시각은 앱의 "처리 결과" 팝업에 씀
@Getter
public class NotificationSettingResponse {
    private final boolean orderPush;
    private final boolean reviewPush;
    private final boolean marketingPush;
    private final LocalDateTime marketingPushAt;
    private final boolean nightPush;
    private final LocalDateTime nightPushAt;

    public NotificationSettingResponse(UserEntity user) {
        this.orderPush = user.isOrderPush();
        this.reviewPush = user.isReviewPush();
        this.marketingPush = user.isMarketingPush();
        this.marketingPushAt = user.getMarketingPushAt();
        this.nightPush = user.isNightPush();
        this.nightPushAt = user.getNightPushAt();
    }
}
