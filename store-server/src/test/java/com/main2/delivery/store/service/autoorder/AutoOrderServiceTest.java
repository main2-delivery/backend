package com.main2.delivery.store.service.autoorder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.client.ResourceAccessException;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.store.client.AutoOrderClient;
import com.main2.delivery.store.client.AutoOrderClient.IngredientPlan;
import com.main2.delivery.store.client.AutoOrderClient.PlanRequest;
import com.main2.delivery.store.client.AutoOrderClient.PlanResult;
import com.main2.delivery.store.dto.autoorder.AutoOrderDtos.RunResult;
import com.main2.delivery.store.repository.AutoOrderCandidate;
import com.main2.delivery.store.repository.AutoOrderRepository;
import com.main2.delivery.store.tenant.CurrentTenant;
import com.main2.delivery.store.tenant.TenantContext;

// 자동 발주 흐름 (DUDU-42): 신호로 받은 재료 확인 → 거래처별 계산(트랜잭션 밖) → 저장(AutoOrderWriter)
@ExtendWith(MockitoExtension.class)
class AutoOrderServiceTest {

    @Mock AutoOrderRepository repo;
    @Mock AutoOrderClient client;
    @Mock AutoOrderWriter writer;
    @InjectMocks AutoOrderService service;

    private static final LocalDate TODAY = LocalDate.now();

    @BeforeEach
    void tenant() {
        TenantContext.set(new CurrentTenant(1L, "ddip_store_1"));
    }

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    // 우유: 재고 3000 < 안전재고 5000 → 트리거. 원두: 같은 거래처, 재고 넉넉. 컵: 레시피 없음 → 기본 꺼짐
    private static AutoOrderCandidate milk(long stock) {
        return new AutoOrderCandidate(2L, "우유", "ml", stock, 5000, null, TODAY.minusDays(200), true,
                10L, "서울우유", 1, 1000L, "1L", 0);
    }

    private static final AutoOrderCandidate BEANS = new AutoOrderCandidate(1L, "원두", "g", 9000, 2000, null,
            TODAY.minusDays(200), true, 10L, "서울우유", 1, 1000L, "1kg", 0);
    private static final AutoOrderCandidate CUP = new AutoOrderCandidate(3L, "컵", "개", 0, 100, null,
            TODAY.minusDays(200), false, 11L, "포장재", null, 50L, "50개", 0);

    private static PlanResult plan(int milkPacks) {
        return new PlanResult(1, "full", TODAY, List.of(
                new IngredientPlan(2L, "model", 200, List.of(1000.0, 1200.0, 900.0), 3100.0, milkPacks * 1000.0, milkPacks),
                new IngredientPlan(1L, "model", 200, List.of(300.0, 300.0, 300.0), 900.0, 0.0, 0)));
    }

    private static RunResult saved(String action) {
        return new RunResult(10L, "서울우유", action, 55L, List.of("우유"), 1, "full", null);
    }

    private void mlReady(int milkPacks) {
        given(repo.findDailyUsage(any(), any())).willReturn(Map.of());
        given(repo.findInboundDates(anyLong(), anyInt())).willReturn(List.of(TODAY.minusDays(7)));
        given(client.plan(any())).willReturn(plan(milkPacks));
    }

    @Test
    @DisplayName("꺼져 있으면 신호가 와도 아무것도 안 하고, 지금 확인은 400")
    void disabled() {
        given(repo.isEnabled()).willReturn(false);
        service.checkIngredients(List.of(2L));
        assertThatThrownBy(() -> service.run()).isInstanceOf(BusinessException.class);
        assertThat(service.sweep()).isEmpty();
        verifyNoInteractions(client, writer);
    }

    @Test
    @DisplayName("신호가 와도 (재고 + 오고 있는 양) 이 안전재고 이상이면 ml-python 을 부르지 않는다")
    void incomingCovers_noCall() {
        AutoOrderCandidate milkComing = new AutoOrderCandidate(2L, "우유", "ml", 3000, 5000, null, TODAY.minusDays(200), true,
                10L, "서울우유", 1, 1000L, "1L", 4000);   // 확정 발주서로 4000 오는 중
        given(repo.isEnabled()).willReturn(true);
        given(repo.findCandidates()).willReturn(List.of(milkComing, BEANS, CUP));

        service.checkIngredients(List.of(2L));

        verifyNoInteractions(client, writer);
    }

    @Test
    @DisplayName("신호로 받은 재료만 본다: 다른 재료가 안전재고 밑이어도 신호가 없으면 계산하지 않는다")
    void onlySignaledIngredients() {
        given(repo.isEnabled()).willReturn(true);
        given(repo.findCandidates()).willReturn(List.of(milk(3000), BEANS, CUP));

        service.checkIngredients(List.of(1L));   // 원두 신호 (원두는 안전재고 위)

        verifyNoInteractions(client, writer);
    }

    @Test
    @DisplayName("안전재고 밑이면 그 거래처 재료 전부를 계산하고, 저장은 AutoOrderWriter 에 맡긴다")
    void below_plansAndSaves() {
        given(repo.isEnabled()).willReturn(true);
        given(repo.findCandidates()).willReturn(List.of(milk(3000), BEANS, CUP));
        mlReady(3);
        given(writer.save(any(), eq(TODAY))).willReturn(saved("CREATED"));

        service.checkIngredients(List.of(2L));

        // 컵(레시피 없음 → 자동 발주 꺼짐)은 학습에도 안 보내고, 원두는 같은 거래처라 계산 대상, N = 마지막 입고부터 7일
        ArgumentCaptor<PlanRequest> req = ArgumentCaptor.forClass(PlanRequest.class);
        verify(client).plan(req.capture());
        assertThat(req.getValue().ingredients()).extracting(AutoOrderClient.IngredientIn::ingredientId).containsExactlyInAnyOrder(1L, 2L);
        assertThat(req.getValue().ingredients()).allSatisfy(i -> {
            assertThat(i.plan()).isTrue();
            assertThat(i.horizonDays()).isEqualTo(7);
        });
        ArgumentCaptor<AutoOrderWriter.SupplierPlan> plan = ArgumentCaptor.forClass(AutoOrderWriter.SupplierPlan.class);
        verify(writer).save(plan.capture(), eq(TODAY));
        assertThat(plan.getValue().supplierId()).isEqualTo(10L);
        assertThat(plan.getValue().names()).containsExactly("우유");
        assertThat(plan.getValue().leadTimeDays()).isEqualTo(1);
    }

    @Test
    @DisplayName("지금 확인은 안전재고 밑인 자동 발주 재료 전부를 계산한다")
    void run_allBelow() {
        given(repo.isEnabled()).willReturn(true);
        given(repo.findCandidates()).willReturn(List.of(milk(3000), BEANS, CUP));
        mlReady(3);
        given(writer.save(any(), eq(TODAY))).willReturn(saved("UPDATED"));

        assertThat(service.run().suppliers()).singleElement().satisfies(s -> assertThat(s.action()).isEqualTo("UPDATED"));
    }

    @Test
    @DisplayName("하루 한 번 훑기는 열린 자동 초안에 이미 있는 재료는 다시 계산하지 않는다")
    void sweep_skipsInDraft() {
        given(repo.isEnabled()).willReturn(true);
        given(repo.findOpenDraftIngredientIds()).willReturn(Set.of(2L));
        given(repo.findCandidates()).willReturn(List.of(milk(3000), BEANS, CUP));

        assertThat(service.sweep()).isEmpty();
        verifyNoInteractions(client, writer);
    }

    @Test
    @DisplayName("ml-python 이 실패하면 저장하지 않고 FAILED (그 거래처만)")
    void mlFailure() {
        given(repo.isEnabled()).willReturn(true);
        given(repo.findCandidates()).willReturn(List.of(milk(3000), BEANS));
        given(repo.findDailyUsage(any(), any())).willReturn(Map.of());
        given(repo.findInboundDates(anyLong(), anyInt())).willReturn(List.of());
        given(client.plan(any())).willThrow(new ResourceAccessException("down"));

        assertThat(service.run().suppliers()).singleElement().satisfies(s -> assertThat(s.action()).isEqualTo("FAILED"));
        verifyNoInteractions(writer);
    }

    @Test
    @DisplayName("저장이 실패해도(잠금 대기 초과 등) 예외 없이 FAILED, 다른 거래처는 계속")
    void saveFailure_otherSupplierContinues() {
        AutoOrderCandidate lid = new AutoOrderCandidate(5L, "뚜껑", "개", 10, 100, true, TODAY.minusDays(200), false,
                11L, "포장재", null, 50L, "50개", 0);
        given(repo.isEnabled()).willReturn(true);
        given(repo.findCandidates()).willReturn(List.of(milk(3000), BEANS, lid));
        mlReady(3);
        given(writer.save(any(), eq(TODAY)))
                .willThrow(new org.springframework.dao.CannotAcquireLockException("lock wait timeout"))
                .willReturn(new RunResult(11L, "포장재", "CREATED", 56L, List.of("뚜껑"), 1, "full", null));

        assertThat(service.run().suppliers()).extracting(RunResult::action).containsExactly("FAILED", "CREATED");
    }
}
