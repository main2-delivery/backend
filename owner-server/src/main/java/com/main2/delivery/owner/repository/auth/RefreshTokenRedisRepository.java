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

    // 번호를 꺼내면서 바로 지움 (Redis GETDEL, 한 번에 처리됨)
    // 같은 리프레시로 동시에 두 요청이 와도 한 요청만 ownerId를 받고, 나머지는 null
    public Long consume(String tokenId) {
        String value = redis.opsForValue().getAndDelete(key(tokenId));
        return value == null ? null : Long.valueOf(value);
    }

    // 로그아웃 때 폐기 (재발급은 consume이 꺼내면서 지움)
    public void delete(String tokenId){
        redis.delete(key(tokenId));
    }

    private String key(String tokenId){
        return PREFIX + tokenId;
    }
}
