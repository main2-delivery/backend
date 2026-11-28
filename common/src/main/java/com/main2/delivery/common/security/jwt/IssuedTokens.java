package com.main2.delivery.common.security.jwt;

import lombok.Getter;

// 로그인 한 번에 발급한 토큰 묶음 (고객·업주 공통). 컨트롤러가 이걸로 쿠키를 만든다
@Getter
public class IssuedTokens {

    private final Long id;              // 고객이면 userId, 업주면 ownerId
    private final String accessToken;
    private final String refreshToken;

    public IssuedTokens( Long id, String accessToken, String refreshToken){
        this.id = id;
        this.accessToken = accessToken;
        this.refreshToken = refreshToken;
    }
}
