package com.main2.delivery.customer.dto.me;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

// 바꿀 항목만 보냄 (null은 그대로) 앱은 토글 하나 누를 때마다 그 항목만 보냄
@Getter
@Setter
@NoArgsConstructor
public class NotificationSettingRequest {
    private Boolean orderPush;
    private Boolean reviewPush;
    private Boolean marketingPush;
    private Boolean nightPush;
}
