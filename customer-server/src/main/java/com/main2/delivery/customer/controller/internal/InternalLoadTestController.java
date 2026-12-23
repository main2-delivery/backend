package com.main2.delivery.customer.controller.internal;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.customer.repository.store.MenuBoardCacheRepository;
import com.main2.delivery.customer.repository.store.MenuBoardCacheSwitch;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;

// 부하 테스트 전용 API (DUDU-63 후속: 메뉴판 캐시를 켜고 끄며 한 그래프로 비교)
// ddip.loadtest.enabled=true 일 때만 생김 → 기본·배포에는 이 API가 아예 없음 (404)
// /internal/** 이라 X-Internal-Api-Key 가 맞아야 부를 수 있음
@RestController
@RequestMapping("/internal/loadtest")
@ConditionalOnProperty(name = "ddip.loadtest.enabled", havingValue = "true")
public class InternalLoadTestController {

    private final MenuBoardCacheSwitch cacheSwitch;
    private final MenuBoardCacheRepository menuBoardCache;

    public InternalLoadTestController(MenuBoardCacheSwitch cacheSwitch,
                                      MenuBoardCacheRepository menuBoardCache,
                                      MeterRegistry meterRegistry) {
        this.cacheSwitch = cacheSwitch;
        this.menuBoardCache = menuBoardCache;
        // Grafana 에서 켜짐(1)/꺼짐(0) 구간을 보이게: ddip_menu_board_cache_enabled
        Gauge.builder("ddip.menu.board.cache.enabled", cacheSwitch, s -> s.isEnabled() ? 1 : 0)
                .description("메뉴판 캐시 스위치 (1 켜짐, 0 꺼짐)")
                .register(meterRegistry);
    }

    // 캐시 켜기/끄기. 켤 때 storeId를 주면 그 가게 캐시를 비움 → 첫 요청이 DB에서 읽어 채움
    @PutMapping("/menu-board-cache")
    public ApiResponse<Boolean> change(@RequestParam boolean enabled,
                                       @RequestParam(required = false) Long storeId) {
        if (enabled && storeId != null) {
            menuBoardCache.evict(storeId);
        }
        cacheSwitch.set(enabled);
        return ApiResponse.ok(cacheSwitch.isEnabled());
    }
}
