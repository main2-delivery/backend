package com.main2.delivery.customer.service.voice;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.customer.client.voice.VoiceAgentClient;
import com.main2.delivery.customer.dto.cart.CartResponse;
import com.main2.delivery.customer.dto.search.SearchStoreResponse;
import com.main2.delivery.customer.dto.store.MenuResponse;
import com.main2.delivery.customer.dto.store.StoreListResponse;
import com.main2.delivery.customer.dto.voice.VoiceAgentRequest;
import com.main2.delivery.customer.dto.voice.VoiceAgentResult;
import com.main2.delivery.customer.dto.voice.VoiceNearbyStore;
import com.main2.delivery.customer.dto.voice.VoiceParseRequest;
import com.main2.delivery.customer.dto.voice.VoiceParseResponse;
import com.main2.delivery.customer.exception.VoiceErrorCode;
import com.main2.delivery.customer.service.cart.CartService;
import com.main2.delivery.customer.service.search.SearchService;
import com.main2.delivery.customer.service.store.StoreService;
import com.main2.delivery.customer.service.store.StoreSort;

import lombok.RequiredArgsConstructor;

// 음성 주문 해석: 배달 가능 가게를 골라 ml-python 에 넘기고, 돌아온 장바구니 초안을 DB 로 다시 검증
// 장바구니에 담지는 않음 (앱이 결과를 받아 기존 장바구니 API 로 담음)
@Service
@RequiredArgsConstructor
public class VoiceOrderService {

    private static final int MAX_STORES = 50;   // 에이전트에 넘길 가게 수 (추천순 상위)
    private static final int MAX_QUANTITY = 20;
    private static final int MAX_SEARCH = 10;   // 근처 검색 결과 수 (가까운 순)
    private static final int MAX_PAGES = 20;    // 배달 가능 여부 확인할 때 볼 가게 목록 페이지 수 (50 × 20)

    private final StoreService storeService;
    private final SearchService searchService;
    private final CartService cartService;
    private final VoiceAgentClient voiceAgentClient;

    public VoiceParseResponse parse(Long userId, VoiceParseRequest req) {
        // 1) 이 고객에게 배달 가능한 가게 상위 50곳 (기본 주소 기준). 영업 종료는 뺌. 나머지는 에이전트가 근처 검색으로 찾음
        Map<Long, StoreListResponse> known = new LinkedHashMap<>();
        for (StoreListResponse store : storeService.findStores(userId, null, StoreSort.DEFAULT, 0, MAX_STORES)) {
            if (!"CLOSED".equals(store.getStatus())) {
                known.put(store.getStoreId(), store);
            }
        }
        // 가게 화면에서 말했으면 그 가게가 상위 50곳 밖이어도 배달 가능하면 넣음
        if (req.storeId() != null && deliverable(userId, req.storeId(), known) == null) {
            throw new BusinessException(VoiceErrorCode.VOICE_STORE_NOT_DELIVERABLE);
        }

        // 2) 가게 목록 + 최소주문금액 (가게 화면이면 그 가게 메뉴판·가격도 같이 → 에이전트가 한 번에 고름)
        List<VoiceAgentRequest.Store> stores = new ArrayList<>();
        for (StoreListResponse s : known.values()) {
            List<VoiceAgentRequest.Menu> menus = s.getStoreId().equals(req.storeId()) ? menusForAgent(s.getStoreId()) : null;
            stores.add(new VoiceAgentRequest.Store(s.getStoreId(), s.getStoreName(), s.getMinOrderAmount(), menus));
        }

        // 3) 지금 장바구니 (같은 가게에 더 담으면 최소주문금액 계산에 더함). 비었으면 null
        CartResponse cart = cartService.getCart(userId);
        VoiceAgentRequest.Cart cartInfo = cart.getStoreId() == null ? null
                : new VoiceAgentRequest.Cart(cart.getStoreId(), cart.getMenuAmount());

        // 4) ml-python 에이전트
        VoiceAgentResult result = voiceAgentClient.parse(
                new VoiceAgentRequest(userId, req.text().trim(), req.storeId(), stores, cartInfo));
        if (result == null || result.status() == null) {
            throw new BusinessException(VoiceErrorCode.VOICE_RESULT_INVALID);
        }
        List<String> unmatched = result.unmatched() == null ? List.of() : result.unmatched();
        if (!"PROPOSAL".equals(result.status())) {
            StoreListResponse store = result.storeId() == null ? null : deliverable(userId, result.storeId(), known);
            List<VoiceParseResponse.Choice> choices = new ArrayList<>();
            if (result.choices() != null) {
                for (VoiceAgentResult.Choice c : result.choices()) {
                    choices.add(new VoiceParseResponse.Choice(c.storeId(), c.storeName(), c.distanceM()));
                }
            }
            return new VoiceParseResponse(result.status(), result.storeId(), store == null ? null : store.getStoreName(),
                    List.of(), 0, unmatched, result.question(), result.source(), choices);
        }

        // 5) 다시 검증: 배달 가능한 가게인지(검색으로 찾은 가게 포함), 그 가게의 주문 가능 메뉴인지, 수량. 이름·가격은 DB 값으로
        //    최소주문금액은 여기서 막지 않음 (모자라면 장바구니 화면의 주문 버튼이 꺼짐)
        Long storeId = result.storeId();
        StoreListResponse store = storeId == null ? null : deliverable(userId, storeId, known);
        if (store == null || result.items() == null || result.items().isEmpty()) {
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
        return new VoiceParseResponse("PROPOSAL", storeId, store.getStoreName(), items, menuAmount,
                unmatched, null, result.source(), List.of());
    }

    // 에이전트 도구: 배달 가능한 가게 전체(반경)에서 가게·메뉴 이름으로 찾기 (지환 검색 재사용, 가까운 순, 영업 종료 제외)
    public List<VoiceNearbyStore> searchForAgent(Long userId, String query) {
        List<VoiceNearbyStore> result = new ArrayList<>();
        try {
            for (SearchStoreResponse hit : searchService.search(userId, query, 0, MAX_SEARCH).getStores()) {
                StoreListResponse s = hit.getStore();
                if (!"CLOSED".equals(s.getStatus())) {
                    result.add(new VoiceNearbyStore(s.getStoreId(), s.getStoreName(), s.getDistanceM(),
                            s.getMinOrderAmount(), hit.getMatchedMenus()));
                }
            }
        } catch (BusinessException e) {
            return List.of();   // 검색어가 비었거나 30자 초과 → 에이전트에는 "결과 없음"
        }
        return result;
    }

    // 배달 가능한 가게면 그 가게, 아니면 null. 상위 50곳에 없으면 다음 페이지들까지 확인 (근처 검색으로 찾은 가게용)
    private StoreListResponse deliverable(Long userId, Long storeId, Map<Long, StoreListResponse> known) {
        if (known.containsKey(storeId)) {
            return known.get(storeId);
        }
        for (int page = 1; page < MAX_PAGES; page++) {
            List<StoreListResponse> stores = storeService.findStores(userId, null, StoreSort.DEFAULT, page, MAX_STORES);
            for (StoreListResponse s : stores) {
                if (s.getStoreId().equals(storeId) && !"CLOSED".equals(s.getStatus())) {
                    known.put(storeId, s);
                    return s;
                }
            }
            if (stores.size() < MAX_STORES) {
                break;   // 마지막 페이지
            }
        }
        return null;
    }

    // 에이전트에 줄 메뉴판 (이름·가격). 내부 API 에서도 씀
    public List<VoiceAgentRequest.Menu> menusForAgent(Long storeId) {
        List<VoiceAgentRequest.Menu> menus = new ArrayList<>();
        for (MenuResponse menu : orderableMenus(storeId)) {
            menus.add(new VoiceAgentRequest.Menu(menu.getMenuId(), menu.getMenuName(), menu.getPrice()));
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