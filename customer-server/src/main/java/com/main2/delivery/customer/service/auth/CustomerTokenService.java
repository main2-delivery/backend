package com.main2.delivery.customer.service.auth;

import java.util.UUID;

import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Service;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.common.security.AuthErrorCode;
import com.main2.delivery.common.security.jwt.IssuedTokens;
import com.main2.delivery.common.security.jwt.JwtTokenProvider;
import com.main2.delivery.customer.repository.auth.RefreshTokenRedisRepository;

import lombok.RequiredArgsConstructor;

// 로그인 이후의 토큰 관리: 재발급(회전), 로그아웃
@Service
@RequiredArgsConstructor
public class CustomerTokenService {

    private final JwtTokenProvider jwtTokenProvider;
    private final RefreshTokenRedisRepository refreshTokenRepository;

   
    // 재발급: 리프레시 토큰 → 새 액세스·리프레시 (쓴 리프레시는 다시 못 씀)
    // 실패 이유가 무엇이든 AUTH_REFRESH_INVALID 하나 (프론트는 로그인 화면으로)
    public IssuedTokens refresh(String refreshToken) {
        // 1. 쿠키가 없거나 비어 있음
        if(refreshToken == null || refreshToken.isBlank()){
            throw refreshInvaild();
        }

        // 2. 서명,만료 검사 (위조,다른 서버 키,만료면 끝, Redis는 안건드림)
        Jwt jwt;
        try{
            jwt = jwtTokenProvider.decode(refreshToken);
        }catch(JwtException e){
            throw refreshInvaild();
        }

        // 3. 리프레시 토큰검사 (엑세스 토큰이면 jti도 없음)
        if(!JwtTokenProvider.REFRESH.equals(jwt.getClaimAsString(JwtTokenProvider.TYPE_CLAIM))
                || jwt.getId() == null){
            throw refreshInvaild();
        }

        // 4. 번호를 꺼내면서 지움 -> 같은 토큰으로 두 번ㄴ째 요청은 null
        Long userId = Long.valueOf(jwt.getSubject());
        Long savedUserId = refreshTokenRepository.consume(jwt.getId());
        if(savedUserId == null || !savedUserId.equals(userId)){
            throw refreshInvaild();
        }

        // 5. 새 번호로 다시 발급 (회전)
        String newTokenId = UUID.randomUUID().toString();
        refreshTokenRepository.save(newTokenId, userId, jwtTokenProvider.getRefreshTtl());

        return new IssuedTokens(
            userId, 
            jwtTokenProvider.createAccessToken(userId),
            jwtTokenProvider.createRefreshToken(userId, newTokenId));
    }

    // 로그아웃: 리프레시 번호를 폐기 (토큰이 없거나 이상해도 실패시키지 않음)
    public void logout(String refreshToken){
        if (refreshToken == null || refreshToken.isBlank()){
            return;
        }

        Jwt jwt;
        try{
            jwt = jwtTokenProvider.decode(refreshToken);
        }catch(JwtException e){
            return; // 위조,다른 서버,만료: 지울 번호를 믿을 수 없음 (만료면 Redis에서 이미 제거)
        }

        if(!JwtTokenProvider.REFRESH.equals(jwt.getClaimAsString(JwtTokenProvider.TYPE_CLAIM))
                || jwt.getId() == null){
            return ;
        }

        refreshTokenRepository.delete(jwt.getId());


    }

    private BusinessException refreshInvaild(){
        return new BusinessException(AuthErrorCode.AUTH_REFRESH_INVALID);
    }
}
