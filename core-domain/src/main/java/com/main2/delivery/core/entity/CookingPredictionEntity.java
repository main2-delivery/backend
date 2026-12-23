package com.main2.delivery.core.entity;

import java.time.LocalDateTime;
import java.util.Map;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 조리 시간 예측·접수 기록 (DUDU-117, V29). 주문 1건 = 1줄
// 기록용이라 연관관계 없이 번호만 복사 (eta_observation 과 같은 방식)
// 학습 정답(가상 분) = (orders.cooked_at - orders.accepted_at) × simSpeed → 실제 조리 분은 저장하지 않음
@Entity
@Table(name = "cooking_prediction")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CookingPredictionEntity extends BaseTimeEntity {

    @Id
    @Column(name = "order_id")
    private Long orderId;

    @Column(name = "store_id", nullable = false)
    private Long storeId;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "request_mode", nullable = false, length = 10)
    private CookingRequestMode requestMode;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 10)
    private CookingPredictionSource source;

    @Column(name = "model_version", length = 64)
    private String modelVersion;

    @Column(name = "p50_minutes")
    private Double p50Minutes;

    @Column(name = "p75_minutes")
    private Double p75Minutes;

    @Column(name = "display_minutes")
    private Integer displayMinutes;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(length = 20)
    private CookingDecision decision;

    // 예측 때 넣은 입력 13개 (이름 → 값). 다시 학습할 때 그대로 꺼내 씀
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "json")
    private Map<String, Object> features;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "accepted_kind", length = 10)
    private CookingAcceptKind acceptedKind;

    @Column(name = "promised_minutes")
    private Integer promisedMinutes;

    // 접수 순간 배속 (DUDU-58). 완료 때 배속을 읽으면 틀리므로 접수 때 한 번만 저장
    @Column(name = "sim_speed")
    private Double simSpeed;

    @Column(name = "predicted_at")
    private LocalDateTime predictedAt;

    @Column(name = "accepted_at")
    private LocalDateTime acceptedAt;

    // 점주가 팝업을 건드려 자동 접수·거절 예약을 멈춘 시각 (DUDU-119). 있으면 점주가 직접 처리
    @Column(name = "auto_held_at")
    private LocalDateTime autoHeldAt;

    // [1] 새 주문에 예측을 붙임 (접수 전)
    public static CookingPredictionEntity predicted(Long orderId, Long storeId, CookingRequestMode mode,
            CookingPredictionSource source, String modelVersion, Double p50Minutes, Double p75Minutes,
            Integer displayMinutes, CookingDecision decision, Map<String, Object> features, LocalDateTime predictedAt) {
        CookingPredictionEntity p = new CookingPredictionEntity();
        p.orderId = orderId;
        p.storeId = storeId;
        p.applyPrediction(mode, source, modelVersion, p50Minutes, p75Minutes, displayMinutes, decision, features, predictedAt);
        return p;
    }

    // [2] 예측 없이 접수된 주문 (ml-python·통계 모두 실패) → 배속만이라도 남겨야 나중에 학습 정답을 계산할 수 있음
    public static CookingPredictionEntity acceptedWithoutPrediction(Long orderId, Long storeId,
            CookingAcceptKind kind, int promisedMinutes, double simSpeed, LocalDateTime acceptedAt) {
        CookingPredictionEntity p = new CookingPredictionEntity();
        p.orderId = orderId;
        p.storeId = storeId;
        p.requestMode = CookingRequestMode.NORMAL;
        p.source = CookingPredictionSource.NONE;
        p.accept(kind, promisedMinutes, simSpeed, acceptedAt);
        return p;
    }

    // [3] 접수 전이면 예측을 새 값으로 바꿈 (바쁨 모드를 켠 뒤 다시 예측한 경우 등). 접수 뒤에는 그대로 둠 → false
    public boolean updatePrediction(CookingRequestMode mode, CookingPredictionSource source, String modelVersion,
            Double p50Minutes, Double p75Minutes, Integer displayMinutes, CookingDecision decision,
            Map<String, Object> features, LocalDateTime predictedAt) {
        if (isAccepted()) {
            return false;
        }
        applyPrediction(mode, source, modelVersion, p50Minutes, p75Minutes, displayMinutes, decision, features, predictedAt);
        return true;
    }

    // [4] 접수 기록 (점주 직접 / 바쁨 모드 자동). 한 주문은 한 번만 접수됨
    public void accept(CookingAcceptKind kind, int promisedMinutes, double simSpeed, LocalDateTime acceptedAt) {
        if (isAccepted()) {
            throw new IllegalStateException("이미 접수 기록이 있는 주문입니다. orderId=" + orderId);
        }
        if (simSpeed < 1 || simSpeed > 60) {
            throw new IllegalArgumentException("배속은 1~60 이어야 합니다. simSpeed=" + simSpeed);
        }
        this.acceptedKind = kind;
        this.promisedMinutes = promisedMinutes;
        this.simSpeed = simSpeed;
        this.acceptedAt = acceptedAt;
    }

    // 자동 처리 멈춤 (처음 한 번만 시각 기록)
    public void holdAuto(LocalDateTime now) {
        if (autoHeldAt == null) {
            autoHeldAt = now;
        }
    }

    public boolean isAutoHeld() {
        return autoHeldAt != null;
    }

    public boolean isAccepted() {
        return acceptedKind != null;
    }

    private void applyPrediction(CookingRequestMode mode, CookingPredictionSource source, String modelVersion,
            Double p50Minutes, Double p75Minutes, Integer displayMinutes, CookingDecision decision,
            Map<String, Object> features, LocalDateTime predictedAt) {
        this.requestMode = mode;
        this.source = source;
        this.modelVersion = modelVersion;
        this.p50Minutes = p50Minutes;
        this.p75Minutes = p75Minutes;
        this.displayMinutes = displayMinutes;
        this.decision = decision;
        this.features = features;
        this.predictedAt = predictedAt;
    }
}
