package com.main2.delivery.owner.dto.auth;

import lombok.Getter;

// 토큰은 쿠키로만 내려감. 본문에는 번호만
@Getter
public class OwnerLoginResponse {

    private final Long ownerId;

    public OwnerLoginResponse(Long ownerId){
        this.ownerId = ownerId;
    }
}
