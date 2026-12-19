package com.main2.delivery.store.service.menu;

import java.time.Instant;
import java.util.List;

import org.springframework.stereotype.Service;

import com.main2.delivery.common.event.MenuEvent;
import com.main2.delivery.store.dto.menu.MenuResponse;
import com.main2.delivery.store.repository.MenuRepository;
import com.main2.delivery.store.repository.TenantRepository;
import com.main2.delivery.store.repository.TenantRow;
import com.main2.delivery.store.service.menu.OwnerMenuReader.OwnerMenu;
import com.main2.delivery.store.tenant.CurrentTenant;
import com.main2.delivery.store.tenant.TenantContext;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// [목적] 업주 서버 메뉴 → 이 매장 menu 복사본
//  - 전체 복사(syncAll): 가입할 때, 복사본이 비어 있을 때, 점주가 "다시 불러오기" 할 때 (내부 API)
//  - 한 건 반영(apply)  : 업주 서버가 메뉴를 바꿀 때마다 (RabbitMQ)
@Slf4j
@Service
@RequiredArgsConstructor
public class MenuSyncService {
    private final MenuRepository menuRepository;
    private final TenantRepository tenantRepository;
    private final OwnerMenuReader ownerMenuReader;

    // [목적] 전체 복사. 요청 밖(가입)에서도 부를 수 있게 매장을 받아 그 매장으로 잠깐 일함
    //  syncedAt 은 조회 "전"에 찍음 → 조회 결과는 적어도 이 시각 이후 상태
    //  → 이보다 옛 이벤트가 늦게 와도 무시되고, 더 새 이벤트는 그대로 반영됨
    public int syncAll(CurrentTenant tenant){
        Instant syncedAt = Instant.now();
        List<OwnerMenu> menus = ownerMenuReader.findMenus(tenant.storeId());

        TenantContext.run(tenant, () -> {
            for (OwnerMenu m : menus){
                menuRepository.upsert(m.menuId(), m.name(), m.price(), false, syncedAt);
            }
            menuRepository.markDeletedExcept(menus.stream().map(OwnerMenu::menuId).toList(), syncedAt);
        });
        log.info("메뉴 전체 복사 storeId={} count={}", tenant.storeId(), menus.size());
        return menus.size();
    }

    // [목적] MQ 로 받은 메뉴 변경 한 건 반영. 가입 안 한 가게는 조용히 무시 (예외 → 재시도·DLQ 로 갈 필요 없음)
    public void apply(MenuEvent event){
        TenantRow tenant = tenantRepository.findByStoreId(event.storeId())
                .filter(TenantRow::isActive)
                .orElse(null);
        if (tenant == null){
            log.debug("가입 안 한 가게의 메뉴 이벤트 무시 storeId={} menuId={}", event.storeId(), event.menuId());
            return;
        }
        TenantContext.run(new CurrentTenant(tenant.storeId(), tenant.schemaName()), () ->
                menuRepository.upsert(event.menuId(), event.name(), event.price(), event.deleted(), event.occurredAt()));
    }

    // [목적] 레시피 화면용 메뉴 목록. 한 번도 복사 못 했으면(가입 때 업주 서버 꺼짐 등) 여기서 다시 시도
    //  다시 시도도 실패하면 빈 목록 (화면은 "메뉴 없음" + 다시 불러오기)
    public List<MenuResponse> getMenus(){
        if (menuRepository.isEmpty()){
            try{
                syncAll(TenantContext.get());
            } catch (RuntimeException e){
                log.warn("메뉴 복사 재시도 실패 storeId={} : {}", TenantContext.get().storeId(), e.getMessage());
            }
        }
        return menuRepository.findAll().stream().map(MenuResponse::new).toList();
    }

    // [목적] 점주가 "다시 불러오기": MQ 를 놓쳤어도 지금 원본과 똑같이 맞춤. 실패하면 503 그대로
    public List<MenuResponse> resync(){
        syncAll(TenantContext.get());
        return menuRepository.findAll().stream().map(MenuResponse::new).toList();
    }
}