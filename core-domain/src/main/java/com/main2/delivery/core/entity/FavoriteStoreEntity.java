package com.main2.delivery.core.entity;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 찜한 가게 (고객 1명이 가게 1곳을 한번만: UNIQUE user_id + store_id)
// 테이블에 update_at이 없어서 BaseTimeEntity를 상속하지 않음(ddl-auto: validate가 컬럼을 검사)
@Entity 
@Table (name = "favorite_store")
@Getter 
@NoArgsConstructor (access = AccessLevel.PROTECTED)
public class FavoriteStoreEntity {
    @Id 
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "favorite_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private UserEntity user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "store_id", nullable = false)
    private StoreEntity store;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;   // 찜한 시각 (목록 최신순)

    @Builder 
    private FavoriteStoreEntity(UserEntity user, StoreEntity store) {
        this.user = user;
        this.store = store;
        this.createdAt = LocalDateTime.now();
    }
}
