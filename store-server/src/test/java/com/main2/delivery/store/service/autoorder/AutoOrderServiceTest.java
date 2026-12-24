package com.main2.delivery.store.service.autoorder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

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
import com.main2.delivery.store.dto.autoorder.AutoOrderDtos.RunResponse;
import com.main2.delivery.store.dto.purchaseorder.PurchaseOrderCreateRequest;
import com.main2.delivery.store.dto.purchaseorder.PurchaseOrderResponse;
import com.main2.delivery.store.dto.purchaseorder.PurchaseOrderUpdateRequest;
import com.main2.delivery.store.repository.AutoOrderCandidate;
import com.main2.delivery.store.repository.AutoOrderRepository;
import com.main2.delivery.store.repository.AutoOrderRepository.OpenDraft;
import com.main2.delivery.store.service.purchaseorder.PurchaseOrderService;
import com.main2.delivery.store.tenant.CurrentTenant;
import com.main2.delivery.store.tenant.TenantContext;

// 자동 발주 흐름 (DUDU-42): 트리거 → 거래처별 계산 → 초안 만들기·고치기
@ExtendWith(MockitoExtension.class)
class AutoOrderServiceTest {

    @Mock AutoOrderRepository repo;
    @Mock AutoOrderClient client;
    @Mock PurchaseOrderService purchaseOrderService;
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

    private static PurchaseOrderResponse po(long id) {
        return new PurchaseOrderResponse(id, 10L, "서울우유", "DRAFT", "초안", null, null, 0, null, null, null, List.of(), List.of());
    }

    @Test
    @DisplayName("꺼져 있으면 트리거는 아무것도 안 하고, 지금 확인은 400")
    void disabled() {
        given(repo.lockAndCheckEnabled()).willReturn(false);
        assertThat(service.check(false).suppliers()).isEmpty();
        assertThatThrownBy(() -> service.check(true)).isInstanceOf(BusinessException.class);
        verifyNoInteractions(client, purchaseOrderService);
    }

    @Test
    @DisplayName("안전재고 위면 ml-python 을 부르지 않는다")
    void aboveSafety_noCall() {
        given(repo.lockAndCheckEnabled()).willReturn(true);
        given(repo.findCandidates()).willReturn(List.of(milk(6000), BEANS, CUP));
        assertThat(service.check(false).suppliers()).isEmpty();
        verifyNoInteractions(client);
    }

    @Test
    @DisplayName("안전재고 밑이면 그 거래처 재료를 계산해서 초안을 만들고, 시킬 양이 있는 재료만 담는다")
    void below_createsDraft() {
        given(repo.lockAndCheckEnabled()).willReturn(true);
        given(repo.findCandidates()).willReturn(List.of(milk(3000), BEANS, CUP));
        given(repo.findOpenDraft(10L)).willReturn(Optional.empty());
        given(repo.findLastPlannedOn(10L)).willReturn(Optional.empty());
        given(repo.findDailyUsage(any(), any())).willReturn(Map.of());
        given(repo.findInboundDates(anyLong(), anyInt())).willReturn(List.of(TODAY.minusDays(7)));
        given(client.plan(any())).willReturn(plan(3));
        given(purchaseOrderService.create(any())).willReturn(po(55L));
        given(repo.insertPlan(any(), any(), any(), any())).willReturn(9L);

        RunResponse r = service.check(false);

        assertThat(r.suppliers()).singleElement().satisfies(s -> {
            assertThat(s.action()).isEqualTo("CREATED");
            assertThat(s.purchaseOrderId()).isEqualTo(55L);
            assertThat(s.triggeredBy()).containsExactly("우유");
        });
        ArgumentCaptor<PurchaseOrderCreateRequest> created = ArgumentCaptor.forClass(PurchaseOrderCreateRequest.class);
        verify(purchaseOrderService).create(created.capture());
        assertThat(created.getValue().items()).singleElement().satisfies(i -> {
            assertThat(i.ingredientId()).isEqualTo(2L);
            assertThat(i.packCount()).isEqualTo(3L);
        });
        assertThat(created.getValue().expectedDate()).isEqualTo(TODAY.plusDays(1));   // 배송기간 1일

        // 컵(레시피 없음 → 자동 발주 꺼짐)은 학습에도 안 보내고, 원두는 같은 거래처라 계산 대상, N = 마지막 입고부터 7일
        ArgumentCaptor<PlanRequest> req = ArgumentCaptor.forClass(PlanRequest.class);
        verify(client).plan(req.capture());
        assertThat(req.getValue().ingredients()).extracting(AutoOrderClient.IngredientIn::ingredientId).containsExactlyInAnyOrder(1L, 2L);
        assertThat(req.getValue().ingredients()).allSatisfy(i -> {
            assertThat(i.plan()).isTrue();
            assertThat(i.horizonDays()).isEqualTo(7);
        });
    }

    @Test
    @DisplayName("확정 안 된 자동 초안이 있으면 새로 만들지 않고 고친다")
    void openDraft_updates() {
        given(repo.lockAndCheckEnabled()).willReturn(true);
        given(repo.findCandidates()).willReturn(List.of(milk(3000), BEANS));
        given(repo.findOpenDraft(10L)).willReturn(Optional.of(new OpenDraft(55L, TODAY.minusDays(1))));
        given(repo.findLastPlannedOn(10L)).willReturn(Optional.of(TODAY.minusDays(1)));
        given(repo.findDailyUsage(any(), any())).willReturn(Map.of());
        given(repo.findInboundDates(anyLong(), anyInt())).willReturn(List.of());
        given(client.plan(any())).willReturn(plan(2));
        given(purchaseOrderService.update(eq(55L), any(PurchaseOrderUpdateRequest.class))).willReturn(po(55L));
        given(repo.insertPlan(any(), any(), any(), any())).willReturn(9L);

        assertThat(service.check(false).suppliers()).singleElement()
                .satisfies(s -> assertThat(s.action()).isEqualTo("UPDATED"));
        verify(purchaseOrderService, never()).create(any());
    }

    @Test
    @DisplayName("같은 거래처는 하루 한 번만 계산 (주문마다 ml-python 을 부르지 않음). 지금 확인은 다시 계산")
    void sameDay_skipped_unlessForced() {
        given(repo.lockAndCheckEnabled()).willReturn(true);
        given(repo.findCandidates()).willReturn(List.of(milk(3000), BEANS));
        given(repo.findOpenDraft(10L)).willReturn(Optional.empty());
        given(repo.findLastPlannedOn(10L)).willReturn(Optional.of(TODAY));
        given(repo.findOrderedToday(10L, TODAY)).willReturn(java.util.Set.of(2L));   // 우유는 오늘 이미 초안에 들어감

        assertThat(service.check(false).suppliers()).singleElement()
                .satisfies(s -> assertThat(s.action()).isEqualTo("SKIPPED_TODAY"));
        verifyNoInteractions(client);

        given(repo.findDailyUsage(any(), any())).willReturn(Map.of());
        given(repo.findInboundDates(anyLong(), anyInt())).willReturn(List.of());
        given(client.plan(any())).willReturn(plan(0));
        given(repo.insertPlan(any(), any(), any(), any())).willReturn(9L);
        assertThat(service.check(true).suppliers()).singleElement()
                .satisfies(s -> assertThat(s.action()).isEqualTo("NO_ORDER"));
    }

    @Test
    @DisplayName("오늘 계산했어도 새로 안전재고 밑으로 내려간 재료가 있으면 다시 계산해서 초안을 고친다")
    void sameDay_newIngredientBelow_replans() {
        AutoOrderCandidate whip = new AutoOrderCandidate(7L, "휘핑크림", "g", 100, 437, null, TODAY.minusDays(200), true,
                10L, "서울우유", 1, 1000L, "1kg", 0);
        given(repo.lockAndCheckEnabled()).willReturn(true);
        given(repo.findCandidates()).willReturn(List.of(milk(3000), BEANS, whip));
        given(repo.findOpenDraft(10L)).willReturn(Optional.of(new OpenDraft(55L, TODAY)));
        given(repo.findLastPlannedOn(10L)).willReturn(Optional.of(TODAY));
        given(repo.findOrderedToday(10L, TODAY)).willReturn(java.util.Set.of(2L));   // 우유만 들어가 있음
        given(repo.findDailyUsage(any(), any())).willReturn(Map.of());
        given(repo.findInboundDates(anyLong(), anyInt())).willReturn(List.of());
        given(client.plan(any())).willReturn(plan(2));
        given(purchaseOrderService.update(eq(55L), any(PurchaseOrderUpdateRequest.class))).willReturn(po(55L));
        given(repo.insertPlan(any(), any(), any(), any())).willReturn(9L);

        assertThat(service.check(false).suppliers()).singleElement()
                .satisfies(s -> assertThat(s.action()).isEqualTo("UPDATED"));
    }

    @Test
    @DisplayName("ml-python 이 실패해도 예외 없이 FAILED 로 넘어간다 (차감은 이미 끝남)")
    void mlFailure() {
        given(repo.lockAndCheckEnabled()).willReturn(true);
        given(repo.findCandidates()).willReturn(List.of(milk(3000), BEANS));
        given(repo.findOpenDraft(10L)).willReturn(Optional.empty());
        given(repo.findLastPlannedOn(10L)).willReturn(Optional.empty());
        given(repo.findDailyUsage(any(), any())).willReturn(Map.of());
        given(repo.findInboundDates(anyLong(), anyInt())).willReturn(List.of());
        given(client.plan(any())).willThrow(new ResourceAccessException("down"));

        assertThat(service.check(false).suppliers()).singleElement()
                .satisfies(s -> assertThat(s.action()).isEqualTo("FAILED"));
        verify(purchaseOrderService, never()).create(any());
        verify(repo, never()).insertPlan(any(), any(), any(), any());
    }
}
