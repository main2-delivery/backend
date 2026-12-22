package com.main2.delivery.customer.repository.store;

import java.time.Duration;
import java.util.List;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

import com.main2.delivery.customer.dto.store.MenuResponse;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

// 고객 메뉴판 캐시 (DUDU-63)
// 키: menu-board:{storeId}  값: 메뉴판(List<MenuResponse>)을 JSON 글자로, 10분 뒤 자동 삭제
// 메뉴가 바뀌면 업주 서버(MenuBoardCacheEvictor)가 같은 키를 지운다 → 키 이름을 바꾸면 양쪽 다 바꿀 것
@Slf4j
@Repository
@RequiredArgsConstructor
public class MenuBoardCacheRepository {
    private static final String KEY_PREFIX = "menu-board:";
    private static final Duration TTL = Duration.ofMinutes(10);   // 지우기를 빠뜨려도 10분 뒤엔 새로 읽음
    private static final TypeReference<List<MenuResponse>> MENU_LIST = new TypeReference<>() {};

    private final StringRedisTemplate redis;
    private final JsonMapper jsonMapper;
    private final MenuBoardCacheSwitch cacheSwitch;   // 측정용 스위치 (기본 켜짐)

    // 캐시된 메뉴판. 없거나 Redis 오류면 null → 부르는 쪽이 DB 에서 읽는다
    public List<MenuResponse> find(Long storeId) {
        if (!cacheSwitch.isEnabled()) {
            return null;   // 꺼짐: 캐시를 안 쓰고 DB에서 읽게
        }
        try {
            String json = redis.opsForValue().get(key(storeId));
            if (json == null) {
                return null;
            }
            return jsonMapper.readValue(json, MENU_LIST);
        } catch (RuntimeException e) {
            log.warn("메뉴판 캐시 읽기 실패 storeId={} : {}", storeId, e.getMessage());
            return null;
        }
    }

    // 메뉴판 저장. 실패해도 손님 응답에는 영향 없음 (다음 요청이 DB 에서 다시 읽음)
    public void save(Long storeId, List<MenuResponse> menus) {
        if (!cacheSwitch.isEnabled()) {
            return;
        }
        try {
            redis.opsForValue().set(key(storeId), jsonMapper.writeValueAsString(menus), TTL);
        } catch (RuntimeException e) {
            log.warn("메뉴판 캐시 저장 실패 storeId={} : {}", storeId, e.getMessage());
        }
    }

    // 가게 메뉴판 캐시 지우기 (측정에서 캐시를 켤 때, 첫 요청이 DB에서 새로 읽어 채우게)
    public void evict(Long storeId) {
        try {
            redis.delete(key(storeId));
        } catch (RuntimeException e) {
            log.warn("메뉴판 캐시 지우기 실패 storeId={} : {}", storeId, e.getMessage());
        }
    }

    private String key(Long storeId) {
        return KEY_PREFIX + storeId;
    }
}