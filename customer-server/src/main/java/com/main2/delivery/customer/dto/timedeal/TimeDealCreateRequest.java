package com.main2.delivery.customer.dto.timedeal;

import java.time.LocalDateTime;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class TimeDealCreateRequest {
    private String brandKeyword;          // 예: BBQ
    private String menuKeyword;           // 예: 황금올리브
    private int discountPercent = 50;     // 반값
    private int totalQuantity = 300;
    private LocalDateTime startsAt;
    private LocalDateTime endsAt;
}