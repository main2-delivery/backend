package com.main2.delivery.owner.event;

import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import com.main2.delivery.common.event.MenuEvent;
import com.main2.delivery.owner.client.MenuEventNotifier;

import lombok.RequiredArgsConstructor;

// [목적] 메뉴 변경이 DB 에 커밋된 뒤에만 보냄 (롤백되면 안 보냄 → 매장 관리에 없는 메뉴가 생기지 않음)
@Component
@RequiredArgsConstructor
public class MenuEventListener {
    
    private final MenuEventNotifier menuEventNotifier;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onMenuEvent(MenuEvent event){
        menuEventNotifier.send(event);
    }

}

