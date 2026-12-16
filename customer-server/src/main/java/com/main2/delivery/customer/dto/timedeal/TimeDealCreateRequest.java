package com.main2.delivery.customer.dto.timedeal;

import java.time.LocalDateTime;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class TimeDealCreateRequest {
    private String brandKeyword;          // 예: BBQ (가게 이름에 들어가면 됨)
    private String menuKeyword;           // 예: 황금올리브치킨 (메뉴 이름과 같아야 함, 공백·™ 등 기호는 무시)
    private int discountPercent = 50;     // 반값
    private int totalQuantity = 300;
    private LocalDateTime startsAt;
    private LocalDateTime endsAt;
}