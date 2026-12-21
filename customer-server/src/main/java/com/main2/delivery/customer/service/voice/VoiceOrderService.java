package com.main2.delivery.customer.service.voice;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.customer.client.voice.VoiceAgentClient;
import com.main2.delivery.customer.dto.store.MenuResponse;
import com.main2.delivery.customer.dto.store.StoreListResponse;
import com.main2.delivery.customer.dto.voice.VoiceAgentRequest;
import com.main2.delivery.customer.dto.voice.VoiceAgentResult;
import com.main2.delivery.customer.dto.voice.VoiceParseRequest;
import com.main2.delivery.customer.dto.voice.VoiceParseResponse;
import com.main2.delivery.customer.exception.VoiceErrorCode;
import com.main2.delivery.customer.service.store.StoreService;
import com.main2.delivery.customer.service.store.StoreSort;

import lombok.RequiredArgsConstructor;

// 음성 주문 해석: 배달 가능 가게를 골라 ml-python 에 넘기고, 돌아온 장바구니 초안을 DB 로 다시 검증
// 장바구니에 담지는 않음 (앱 확인 화면에서 사용자가 눌러야 기존 장바구니 API 로 담음)
@Service
@RequiredArgsConstructor
public class VoiceOrderService {

    private static final int MAX_STORES = 50;   // 에이전트에 넘길 가게 수 (추천순 상위)
    private static final int MAX_QUANTITY = 20;

    private final StoreService storeService;
    private final VoiceAgentClient voiceAgentClient;

    public VoiceParseResponse parse(Long userId, VoiceParseRequest req) {
        // 1) 이 고객에게 배달 가능한 가게 (기본 주소 기준). 영업 종료는 뺌
        Map<Long, String> storeNames = new LinkedHashMap<>();
        for (StoreListResponse store : storeService.findStores(userId, null, StoreSort.DEFAULT, 0, MAX_STORES)) {
            if (!"CLOSED".equals(store.getStatus())) {
                storeNames.put(store.getStoreId(), store.getStoreName());
            }
        }
        if (req.storeId() != null && !storeNames.containsKey(req.storeId())) {
            throw new BusinessException(VoiceErrorCode.VOICE_STORE_NOT_DELIVERABLE);
        }

        // 2) 가게 목록 (가게 화면이면 그 가게 메뉴판도 같이 → 에이전트가 한 번에 고름)
        List<VoiceAgentRequest.Store> stores = new ArrayList<>();
        for (Map.Entry<Long, String> e : storeNames.entrySet()) {
            List<VoiceAgentRequest.Menu> menus = e.getKey().equals(req.storeId()) ? menusForAgent(e.getKey()) : null;
            stores.add(new VoiceAgentRequest.Store(e.getKey(), e.getValue(), menus));
        }

        // 3) ml-python 에이전트
        VoiceAgentResult result = voiceAgentClient.parse(
                new VoiceAgentRequest(userId, req.text().trim(), req.storeId(), stores));
        if (result == null || result.status() == null) {
            throw new BusinessException(VoiceErrorCode.VOICE_RESULT_INVALID);
        }
        List<String> unmatched = result.unmatched() == null ? List.of() : result.unmatched();
        if (!"PROPOSAL".equals(result.status())) {
            return new VoiceParseResponse(result.status(), result.storeId(), storeNames.get(result.storeId()),
                    List.of(), 0, unmatched, result.question(), result.source());
        }

        // 4) 다시 검증: 배달 가능한 가게인지, 그 가게의 주문 가능 메뉴인지, 수량. 이름·가격은 DB 값으로
        Long storeId = result.storeId();
        if (storeId == null || !storeNames.containsKey(storeId) || result.items() == null || result.items().isEmpty()) {
            throw new BusinessException(VoiceErrorCode.VOICE_RESULT_INVALID);
        }
        Map<Long, MenuResponse> menuById = new HashMap<>();
        for (MenuResponse menu : orderableMenus(storeId)) {
            menuById.put(menu.getMenuId(), menu);
        }
        List<VoiceParseResponse.Item> items = new ArrayList<>();
        int menuAmount = 0;
        for (VoiceAgentResult.Item item : result.items()) {
            MenuResponse menu = menuById.get(item.menuId());
            Integer qty = item.quantity();
            if (menu == null || qty == null || qty < 1 || qty > MAX_QUANTITY) {
                throw new BusinessException(VoiceErrorCode.VOICE_RESULT_INVALID);
            }
            int amount = menu.getPrice() * qty;
            items.add(new VoiceParseResponse.Item(menu.getMenuId(), menu.getMenuName(), menu.getPrice(), qty, amount));
            menuAmount += amount;
        }
        return new VoiceParseResponse("PROPOSAL", storeId, storeNames.get(storeId), items, menuAmount,
                unmatched, null, result.source());
    }

    // 에이전트에 줄 메뉴판 (이름만). 내부 API 에서도 씀
    public List<VoiceAgentRequest.Menu> menusForAgent(Long storeId) {
        List<VoiceAgentRequest.Menu> menus = new ArrayList<>();
        for (MenuResponse menu : orderableMenus(storeId)) {
            menus.add(new VoiceAgentRequest.Menu(menu.getMenuId(), menu.getMenuName()));
        }
        return menus;
    }

    // 주문 가능한 메뉴: 가격이 있고 품절이 아닌 것 (숨김·삭제는 메뉴판 쿼리에서 이미 빠짐, Redis 캐시 사용)
    private List<MenuResponse> orderableMenus(Long storeId) {
        List<MenuResponse> result = new ArrayList<>();
        for (MenuResponse menu : storeService.findMenus(storeId)) {
            if (menu.getPrice() != null && !menu.isSoldOut()) {
                result.add(menu);
            }
        }
        return result;
    }
}