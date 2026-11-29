package com.main2.delivery.owner.dto.auth;

import com.main2.delivery.core.entity.OwnerEntity;

import lombok.Getter;

// 업주 내 정보: 업주 웹 상단 표시용 (번호·해시·상태는 넣지 않음)
@Getter
public class OwnerMeResponse {

    private final Long ownerId;
    private final String loginId;
    private final String name;

    public OwnerMeResponse(OwnerEntity owner){
        this.ownerId = owner.getId();
        this.loginId = owner.getLoginId();
        this.name = owner.getName();
    }

}
