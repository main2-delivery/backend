package com.main2.delivery.customer.service.auth;

import java.util.UUID;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.common.security.AuthErrorCode;
import com.main2.delivery.common.security.jwt.IssuedTokens;
import com.main2.delivery.common.security.jwt.JwtTokenProvider;
import com.main2.delivery.core.entity.UserEntity;
import com.main2.delivery.customer.dto.auth.CustomerLoginRequest;
import com.main2.delivery.customer.repository.auth.RefreshTokenRedisRepository;
import com.main2.delivery.customer.repository.user.UserRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class CustomerLoginService {
    private static final String ACTIVE = "ACTIVE";

    // 없는 아이디일 때 비교용 가짜 해시. 있는 아이디와 응답 시간을 비슷하게 맞춰서
    // "응답이 빠르면 없는 아이디"로 아이디 존재 여부를 알아내지 못하게 함
    private static final String DUMMY_HASH = "$2a$10$Ql.7SHRYiKj1vYPf55rfl.Sft5Bqc5gRttwMGmjEMRJOx.Q9SsFYS";

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider jwtTokenProvider;
    private final RefreshTokenRedisRepository refreshTokenRepository;

    // 로그인: 아이디,비밀번호,탈퇴 중 무엇이 틀려도 같은 401 (어느 쪽인지 알려주지 않음)
    @Transactional(readOnly = true)
    public IssuedTokens login(CustomerLoginRequest req){
        UserEntity user = userRepository.findByLoginId(req.getLoginId()).orElse(null);

        if(user == null) {
            passwordEncoder.matches(req.getPassword(), DUMMY_HASH); // 결과는 안 씀, 시간 맞추기용
            throw new BusinessException(AuthErrorCode.AUTH_LOGIN_FAILED);
        }
        if(!passwordEncoder.matches(req.getPassword(), user.getPasswordHash())){
            throw new BusinessException(AuthErrorCode.AUTH_LOGIN_FAILED); 
        }
        if(!ACTIVE.equals(user.getStatus())){
            throw new BusinessException(AuthErrorCode.AUTH_LOGIN_FAILED); // 탈퇴 회원
        }

        Long userId = user.getId();
        String tokenId = UUID.randomUUID().toString();  //리프레시 토큰 번호 (jti)
        refreshTokenRepository.save(tokenId, userId, jwtTokenProvider.getRefreshTtl());

        return new IssuedTokens(
            userId, 
            jwtTokenProvider.createAccessToken(userId), 
            jwtTokenProvider.createRefreshToken(userId, tokenId));
    }
}
