package com.main2.delivery.customer.repository.delivery;

import java.math.BigDecimal;

// 위치만 뽑는 조회 결과
public interface GeoPoint {
    BigDecimal getLat();
    BigDecimal getLng();
}
