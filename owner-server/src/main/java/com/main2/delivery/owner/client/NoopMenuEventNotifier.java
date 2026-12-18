package com.main2.delivery.owner.client;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.main2.delivery.common.event.MenuEvent;

// [목적] MQ를 안 쓸 때: 메뉴 이벤트 보내지 않음 (빈이 없어서 서버가 안 뜨는 것 방지)
@Component
@ConditionalOnProperty(name = "ddip.mq.enabled", havingValue = "false", matchIfMissing = true)
public class NoopMenuEventNotifier implements MenuEventNotifier{
    @Override
    public void send(MenuEvent event){
        // MQ 꺼짐: 매장 관리 복사본은 가입, 재시도 때 전체복사로 맞춤
    }
}
