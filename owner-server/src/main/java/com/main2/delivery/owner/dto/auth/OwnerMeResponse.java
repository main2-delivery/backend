package com.main2.delivery.owner.dto.auth;

import com.main2.delivery.core.entity.OwnerEntity;

import lombok.Getter;

// 업주 내 정보: 업주 웹 상단 표시용 (번호·해시·상태는 넣지 않음)
// admin: 업주 웹이 관리자 메뉴를 보여 줄지 정하는 값 (#53). 실제 접근 제한은 서버 인터셉터가 함
@Getter
public class OwnerMeResponse {

    private final Long ownerId;
    private final String loginId;
    private final String name;
    private final boolean admin;

    public OwnerMeResponse(OwnerEntity owner){
        this.ownerId = owner.getId();
        this.loginId = owner.getLoginId();
        this.name = owner.getName();
        this.admin = owner.isAdmin();
    }

}
