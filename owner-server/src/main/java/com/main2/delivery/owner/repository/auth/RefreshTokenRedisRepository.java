package com.main2.delivery.owner.repository.auth;

import java.time.Duration;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;

// 살아 있는 업주 리프레시 토큰 번호(jti) 목록
// 키: refresh:owner:{jti} → ownerId, 수명은 리프레시 토큰과 같음 (지나면 Redis가 알아서 지움)
// 고객과 같은 Redis를 쓰므로 키 앞부분(refresh:owner:)으로 구분
@Repository 
@RequiredArgsConstructor 
public class RefreshTokenRedisRepository {

    private static final String PREFIX = "refresh:owner:";

    private final StringRedisTemplate redis;

    public void save(String tokenId, Long ownerId, Duration ttl) {
        redis.opsForValue().set(key(tokenId), ownerId.toString(), ttl);
    }

    // 재발급할 때 확인 (#32). 없으면 null = 로그아웃했거나 만료된 토큰
    public Long findOwnerId(String tokenId){
        String value = redis.opsForValue().get(ket(tokenId));
        return value == null ? null : Long.valueOf(value);
    }

    // 로그아웃,재발급 때 폐기 (#32)
    public void delete(String tokenId){
        redis.delete(key(tokenId));
    }
    
    private String key(String tokenId){
        return PREFIX + tokenId;
    }
}
