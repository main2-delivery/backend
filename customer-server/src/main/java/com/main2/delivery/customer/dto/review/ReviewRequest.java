package com.main2.delivery.customer.dto.review;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class ReviewRequest {

    private Integer rating;   // 1~5 필수
    private String body;      // 비워도 됨
}