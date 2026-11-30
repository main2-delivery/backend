package com.main2.delivery.customer.dto.auth;

import lombok.Getter;

// 토큰은 쿠키로만 내려감. 본문에는 번호만
@Getter 
public class CustomerLoginResponse {

    private final Long userId;

    public CustomerLoginResponse(Long userId){
        this.userId = userId;
    }
}
