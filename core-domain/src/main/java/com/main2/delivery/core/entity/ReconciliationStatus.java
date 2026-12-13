package com.main2.delivery.core.entity;

public enum ReconciliationStatus {
    OPEN,           // 발견됨 (미해결)
    ACKNOWLEDGED,   // 사람이 확인함 (아직 미해결)
    RESOLVED        // 다음 대사에서 더 이상 안 나옴
}