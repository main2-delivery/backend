package com.main2.delivery.owner.service.menu;

import java.util.List;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import com.main2.delivery.common.event.MenuEvent;
import com.main2.delivery.common.event.MenuEventType;
import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.core.entity.MenuEntity;
import com.main2.delivery.core.entity.StoreEntity;
import com.main2.delivery.owner.dto.menu.InternalMenuResponse;
import com.main2.delivery.owner.dto.menu.MenuCreateResponse;
import com.main2.delivery.owner.dto.menu.MenuFlagRequest;
import com.main2.delivery.owner.dto.menu.MenuRequest;
import com.main2.delivery.owner.dto.menu.MenuResponse;
import com.main2.delivery.owner.exception.OwnerErrorCode;
import com.main2.delivery.owner.repository.menu.MenuBoardCacheEvictor;
import com.main2.delivery.owner.repository.menu.MenuRepository;
import com.main2.delivery.owner.service.store.StoreOwnershipChecker;

import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;

// 메뉴는 메서드마다 직접 꺼내고(없거나 삭제됐으면 404), 내 가게 메뉴인지는 storeOwnershipChecker로 확인(남의 가게 403)
@Service
@RequiredArgsConstructor
public class MenuService {
    private final MenuRepository menuRepository;
    private final StoreOwnershipChecker storeOwnershipChecker;
    private final MenuBoardCacheEvictor menuBoardCacheEvictor;   // 메뉴가 바뀌면 고객 메뉴판 캐시를 지움 (DUDU-63)
    private final ApplicationEventPublisher eventPublisher;     // 매장관리 메뉴 복사본 갱신


    public List<MenuResponse> findMenus(Long ownerId, Long storeId){
        storeOwnershipChecker.checkMyStore(ownerId, storeId);

        return menuRepository.findByStoreIdAndDeletedFalseOrderByIdAsc(storeId).stream().map(MenuResponse::new).toList();
    }

    // [목적] 매장 관리 서버 전체 복사용 (내부 API). 점주 확인 없음 -> /internal 은 API 키로 막혀있음
    public List<InternalMenuResponse> findMenusForSync(Long storeId){
        return menuRepository.findByStoreIdAndDeletedFalseOrderByIdAsc(storeId).stream()
                .map(InternalMenuResponse::new)
                .toList();
    }

    public MenuResponse findMenu(Long ownerId, Long menuId) {
        MenuEntity menu = menuRepository.findByIdAndDeletedFalse(menuId)
            .orElseThrow(() -> new BusinessException(OwnerErrorCode.MENU_NOT_FOUND));
        storeOwnershipChecker.requireMine(menu.getStore(), ownerId);

        return new MenuResponse(menu);
    }



    @Transactional
    public MenuCreateResponse create(Long ownerId, Long storeId, MenuRequest req){
        StoreEntity storeEntity = storeOwnershipChecker.findMyStore(ownerId, storeId);

        MenuEntity menuEntity = MenuEntity.builder()
                                    .store(storeEntity)
                                    .menuName(req.getName())
                                    .description(req.getDescription())
                                    .price(req.getPrice())
                                    .imageUrl(req.getImageUrl())
                                    .build();
        menuRepository.save(menuEntity);
        publish(MenuEventType.MENU_CREATED, menuEntity);
        menuBoardCacheEvictor.evictAfterCommit(storeId);

        return new MenuCreateResponse(menuEntity.getId());
    }

    @Transactional
    public MenuResponse updateMenu(Long ownerId, Long menuId, MenuRequest req) {
        MenuEntity menu = menuRepository.findByIdAndDeletedFalse(menuId)
            .orElseThrow(() -> new BusinessException(OwnerErrorCode.MENU_NOT_FOUND));
        storeOwnershipChecker.requireMine(menu.getStore(), ownerId);

        menu.setMenuName(req.getName());
        menu.setDescription(req.getDescription());
        menu.setPrice(req.getPrice());
        menu.setImageUrl(req.getImageUrl());
        publish(MenuEventType.MENU_UPDATED, menu);
        menuBoardCacheEvictor.evictAfterCommit(menu.getStore().getId());
        return new MenuResponse(menu);
    }

    @Transactional
    public void deleteMenu(Long ownerId, Long menuId) {
        MenuEntity menuEntity = menuRepository.findByIdAndDeletedFalse(menuId)
            .orElseThrow(() -> new BusinessException(OwnerErrorCode.MENU_NOT_FOUND));
        storeOwnershipChecker.requireMine(menuEntity.getStore(), ownerId);

        menuEntity.setDeleted(true);
        publish(MenuEventType.MENU_DELETED, menuEntity);
        menuBoardCacheEvictor.evictAfterCommit(menuEntity.getStore().getId());
    }

    @Transactional
    public MenuResponse changeSoldOut(Long ownerId, Long menuId, MenuFlagRequest req){
        MenuEntity menuEntity = menuRepository.findByIdAndDeletedFalse(menuId)
            .orElseThrow(() -> new BusinessException(OwnerErrorCode.MENU_NOT_FOUND));
        storeOwnershipChecker.requireMine(menuEntity.getStore(), ownerId);

        menuEntity.setSoldOut(req.getValue());
        menuBoardCacheEvictor.evictAfterCommit(menuEntity.getStore().getId());
        return new MenuResponse(menuEntity);
    }

    @Transactional
    public MenuResponse changeHidden(Long ownerId, Long menuId, MenuFlagRequest req){
        MenuEntity menuEntity = menuRepository.findByIdAndDeletedFalse(menuId)
            .orElseThrow(() -> new BusinessException(OwnerErrorCode.MENU_NOT_FOUND));
        storeOwnershipChecker.requireMine(menuEntity.getStore(), ownerId);

        menuEntity.setHidden(req.getValue());
        menuBoardCacheEvictor.evictAfterCommit(menuEntity.getStore().getId());
        return new MenuResponse(menuEntity);
    }

    @Transactional
    public MenuResponse changeRepresentative(Long ownerId, Long menuId, MenuFlagRequest req){
        MenuEntity menuEntity = menuRepository.findByIdAndDeletedFalse(menuId)
            .orElseThrow(() -> new BusinessException(OwnerErrorCode.MENU_NOT_FOUND));
        storeOwnershipChecker.requireMine(menuEntity.getStore(), ownerId);

        menuEntity.setRepresentative(req.getValue());
        menuBoardCacheEvictor.evictAfterCommit(menuEntity.getStore().getId());
        return new MenuResponse(menuEntity);
    }

    // // 메뉴를 복사해서 저장까지 하는 구조 (메뉴 복사의 목적이 무엇인지?)
    // @Transactional
    // public MenuCreateResponse copyMenu(Long ownerId, Long menuId){
    //     MenuEntity menuEntity = menuRepository.findByIdAndDeletedFalse(menuId)
    //         .orElseThrow(() -> new BusinessException(OwnerErrorCode.MENU_NOT_FOUND));
    //     storeOwnershipChecker.requireMine(menuEntity.getStore(), ownerId);

    //     MenuEntity copy = MenuEntity.builder()
    //                         .store(menuEntity.getStore())
    //                         .menuName(menuEntity.getMenuName())
    //                         .description(menuEntity.getDescription())
    //                         .price(menuEntity.getPrice())
    //                         .imageUrl(menuEntity.getImageUrl())
    //                         .build();

    //     MenuCreateResponse response = new MenuCreateResponse(menuRepository.save(copy).getId());
    //     menuBoardCacheEvictor.evictAfterCommit(menuEntity.getStore().getId());
    //     return response;
    // }

    // [목적] 메뉴의 지금 상태 전체를 이벤트로 (커밋 후 MenuEventListener가 보냄)
    private void publish(MenuEventType type, MenuEntity menu){
        eventPublisher.publishEvent(MenuEvent.of(type, menu.getStore().getId(), menu.getId(), menu.getMenuName(), menu.getPrice(), menu.isDeleted()));
    }
}
