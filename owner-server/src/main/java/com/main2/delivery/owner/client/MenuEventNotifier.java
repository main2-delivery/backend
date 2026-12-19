package com.main2.delivery.owner.client;

import com.main2.delivery.common.event.MenuEvent;

public interface MenuEventNotifier {
    void send(MenuEvent event);
}
