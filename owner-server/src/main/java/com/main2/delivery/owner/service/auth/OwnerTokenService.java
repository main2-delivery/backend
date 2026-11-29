package com.main2.delivery.owner.service.auth;

import org.springframework.stereotype.Service;

import com.main2.delivery.common.security.jwt.IssuedTokens;
import com.main2.delivery.common.security.jwt.JwtTokenProvider;
import com.main2.delivery.owner.repository.auth.RefreshTokenRedisRepository;

import lombok.RequiredArgsConstructor;

// 로그인 이후의 토큰 관리: 재발급(회전), 로그아웃
@Service
@RequiredArgsConstructor
public class OwnerTokenService {

    private final JwtTokenProvider jwtTokenProvider;
    private final RefreshTokenRedisRepository refreshTokenRepository;

    // 재발급: 리프레시 토큰 → 새 액세스·리프레시 (쓴 리프레시는 다시 못 씀)
    public IssuedTokens refresh(String refreshToken) {
        throw new UnsupportedOperationException("TDD: 테스트 먼저, 구현은 다음 단계");
    }

    // 로그아웃: 리프레시 번호를 폐기 (토큰이 없거나 이상해도 실패시키지 않음)
    public void logout(String refreshToken) {
        throw new UnsupportedOperationException("TDD: 테스트 먼저, 구현은 다음 단계");
    }
}