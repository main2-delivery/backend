package com.main2.delivery.customer.dto.auth;

import com.main2.delivery.core.entity.UserEntity;

import lombok.Getter;

// 내 정보: 화면 상단 표시·리뷰 작성자 표시용 (번호·해시·상태는 넣지 않음)
@Getter 
public class CustomerMeResponse {

    private final Long userId;
    private final String loginId;
    private final String name;
    private final String nickname;
    private final String profileEmoji;   // null 이면 앱 기본 이모지

    public CustomerMeResponse(UserEntity user){
        this.userId = user.getId();
        this.loginId = user.getLoginId();
        this.name = user.getName();
        this.nickname = user.getNickname();
        this.profileEmoji = user.getProfileEmoji();
    }
}
