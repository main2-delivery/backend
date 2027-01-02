package com.main2.delivery.store.service.autoorder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.main2.delivery.store.client.AutoOrderClient.IngredientPlan;
import com.main2.delivery.store.client.AutoOrderClient.PlanResult;
import com.main2.delivery.store.dto.autoorder.AutoOrderDtos.RunResult;
import com.main2.delivery.store.dto.purchaseorder.PurchaseOrderCreateRequest;
import com.main2.delivery.store.dto.purchaseorder.PurchaseOrderResponse;
import com.main2.delivery.store.dto.purchaseorder.PurchaseOrderUpdateRequest;
import com.main2.delivery.store.repository.AutoOrderCandidate;
import com.main2.delivery.store.repository.AutoOrderPlanItemRow;
import com.main2.delivery.store.repository.AutoOrderRepository;
import com.main2.delivery.store.repository.AutoOrderRepository.PlanRow;
import com.main2.delivery.store.repository.PurchaseOrderItemRow;
import com.main2.delivery.store.repository.PurchaseOrderRepository;
import com.main2.delivery.store.repository.PurchaseOrderRow;
import com.main2.delivery.store.service.purchaseorder.PurchaseOrderService;
import com.main2.delivery.store.service.purchaseorder.PurchaseOrderStatus;
import com.main2.delivery.store.tenant.CurrentTenant;
import com.main2.delivery.store.tenant.TenantContext;

// 자동 발주 저장 (DUDU-42): 거래처 잠금 → 초안 만들기·고치기, 점주가 손댄 품목 보존
@ExtendWith(MockitoExtension.class)
class AutoOrderWriterTest {

    @Mock AutoOrderRepository repo;
    @Mock PurchaseOrderRepository poRepo;
    @Mock PurchaseOrderService purchaseOrderService;
    @InjectMocks AutoOrderWriter writer;

    private static final LocalDate TODAY = LocalDate.now();
    private static final AutoOrderCandidate MILK = new AutoOrderCandidate(2L, "우유", "ml", 3000, 5000, null,
            TODAY.minusDays(200), true, 10L, "서울우유", 1, 1000L, "1L", 0);
    private static final AutoOrderCandidate BEANS = new AutoOrderCandidate(1L, "원두", "g", 1500, 2000, null,
            TODAY.minusDays(200), true, 10L, "서울우유", 1, 1000L, "1kg", 0);

    @BeforeEach
    void tenant() {
        TenantContext.set(new CurrentTenant(1L, "ddip_store_1"));
    }

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    private static AutoOrderWriter.SupplierPlan plan(int milkPacks, int beanPacks) {
        PlanResult r = new PlanResult(1, "full", TODAY, List.of(
                new IngredientPlan(2L, "model", 200, List.of(1000.0), 1000.0, milkPacks * 1000.0, milkPacks),
                new IngredientPlan(1L, "model", 200, List.of(300.0), 300.0, beanPacks * 1000.0, beanPacks)));
        return new AutoOrderWriter.SupplierPlan(10L, "서울우유", 1, List.of(MILK), Map.of(2L, MILK, 1L, BEANS), r);
    }

    private static PurchaseOrderItemRow item(long ingredientId, long packs) {
        return new PurchaseOrderItemRow(ingredientId * 100, ingredientId, "", "", "", 1000, 1000, packs, packs * 1000, 0);
    }

    private static final class PlanItemBuilder {
        static AutoOrderPlanItemRow row(long ingredientId, long packs) {
            return new AutoOrderPlanItemRow(ingredientId, "", "", "model", 200, 1, 0, "", 0, 0, 0, packs * 1000, packs);
        }
    }

    private void openDraft(List<PurchaseOrderItemRow> items, List<AutoOrderPlanItemRow> lastPlanItems) {
        given(repo.findOpenDraftId(10L)).willReturn(Optional.of(55L));
        given(poRepo.findStatusForUpdate(55L)).willReturn(Optional.of(PurchaseOrderStatus.DRAFT));
        given(poRepo.findItems(55L)).willReturn(items);
        given(repo.findLatestPlan(55L)).willReturn(Optional.of(new PlanRow(8L, 55L, 10L, 2L, "full", LocalDateTime.now())));
        given(repo.findPlanItems(8L)).willReturn(lastPlanItems);
        given(poRepo.findById(55L)).willReturn(Optional.of(new PurchaseOrderRow(55L, 10L, "서울우유", PurchaseOrderStatus.DRAFT,
                TODAY.plusDays(3), "점주 메모", 0, items.size(), null, null, null)));
    }

    @Test
    @DisplayName("거래처를 먼저 잠그고, 열린 초안이 없으면 새로 만든다 (시킬 양이 있는 재료만)")
    void noDraft_creates() {
        given(repo.lockSupplier(10L)).willReturn(true);
        given(repo.findOpenDraftId(10L)).willReturn(Optional.empty());
        given(purchaseOrderService.create(any())).willReturn(po(55L));
        given(repo.insertPlan(any(), any(), any(), any())).willReturn(9L);

        RunResult r = writer.save(plan(3, 0), TODAY);

        assertThat(r.action()).isEqualTo("CREATED");
        InOrder order = inOrder(repo, purchaseOrderService);
        order.verify(repo).lockSupplier(10L);
        order.verify(repo).findOpenDraftId(10L);
        order.verify(purchaseOrderService).create(any());
        ArgumentCaptor<PurchaseOrderCreateRequest> created = ArgumentCaptor.forClass(PurchaseOrderCreateRequest.class);
        verify(purchaseOrderService).create(created.capture());
        assertThat(created.getValue().items()).singleElement().satisfies(i -> {
            assertThat(i.ingredientId()).isEqualTo(2L);
            assertThat(i.packCount()).isEqualTo(3L);
        });
        assertThat(created.getValue().expectedDate()).isEqualTo(TODAY.plusDays(1));
    }

    @Test
    @DisplayName("거래처가 삭제됐으면 아무것도 쓰지 않고 FAILED")
    void supplierDeleted() {
        given(repo.lockSupplier(10L)).willReturn(false);

        assertThat(writer.save(plan(3, 0), TODAY).action()).isEqualTo("FAILED");
        verify(purchaseOrderService, never()).create(any());
        verify(repo, never()).insertPlan(any(), any(), any(), any());
    }

    @Test
    @DisplayName("열린 초안이 있으면 고친다: 자동 그대로인 품목은 새 값, 날짜·메모는 그대로")
    void draft_updatesUntouched() {
        given(repo.lockSupplier(10L)).willReturn(true);
        openDraft(List.of(item(2L, 2)), List.of(PlanItemBuilder.row(2L, 2), PlanItemBuilder.row(1L, 0)));
        given(purchaseOrderService.update(eq(55L), any())).willReturn(po(55L));
        given(repo.insertPlan(any(), any(), any(), any())).willReturn(9L);

        assertThat(writer.save(plan(4, 1), TODAY).action()).isEqualTo("UPDATED");

        ArgumentCaptor<PurchaseOrderUpdateRequest> req = ArgumentCaptor.forClass(PurchaseOrderUpdateRequest.class);
        verify(purchaseOrderService).update(eq(55L), req.capture());
        assertThat(req.getValue().items()).extracting(i -> i.ingredientId() + ":" + i.packCount()).containsExactly("2:4", "1:1");
        assertThat(req.getValue().memo()).isEqualTo("점주 메모");
        assertThat(req.getValue().expectedDate()).isEqualTo(TODAY.plusDays(3));
        // 거래처 → 발주서 순서로 잠금
        InOrder order = inOrder(repo, poRepo);
        order.verify(repo).lockSupplier(10L);
        order.verify(poRepo).findStatusForUpdate(55L);
    }

    @Test
    @DisplayName("점주가 고친 수량은 다시 계산해도 그대로 둔다")
    void draft_keepsOwnerEdit() {
        given(repo.lockSupplier(10L)).willReturn(true);
        // 마지막 자동 계산은 우유 2, 점주가 5로 고침
        openDraft(List.of(item(2L, 5)), List.of(PlanItemBuilder.row(2L, 2)));
        given(purchaseOrderService.update(eq(55L), any())).willReturn(po(55L));
        given(repo.insertPlan(any(), any(), any(), any())).willReturn(9L);

        writer.save(plan(3, 1), TODAY);

        ArgumentCaptor<PurchaseOrderUpdateRequest> req = ArgumentCaptor.forClass(PurchaseOrderUpdateRequest.class);
        verify(purchaseOrderService).update(eq(55L), req.capture());
        assertThat(req.getValue().items()).extracting(i -> i.ingredientId() + ":" + i.packCount()).containsExactly("2:5", "1:1");
    }

    @Test
    @DisplayName("점주가 뺀 재료는 다시 넣지 않는다")
    void draft_respectsOwnerRemoval() {
        given(repo.lockSupplier(10L)).willReturn(true);
        // 마지막 자동 계산에 원두 1이 있었는데 점주가 초안에서 뺌
        openDraft(List.of(item(2L, 2)), List.of(PlanItemBuilder.row(2L, 2), PlanItemBuilder.row(1L, 1)));
        given(purchaseOrderService.update(eq(55L), any())).willReturn(po(55L));
        given(repo.insertPlan(any(), any(), any(), any())).willReturn(9L);

        writer.save(plan(3, 2), TODAY);

        ArgumentCaptor<PurchaseOrderUpdateRequest> req = ArgumentCaptor.forClass(PurchaseOrderUpdateRequest.class);
        verify(purchaseOrderService).update(eq(55L), req.capture());
        assertThat(req.getValue().items()).extracting(i -> i.ingredientId() + ":" + i.packCount()).containsExactly("2:3");
    }

    @Test
    @DisplayName("초안을 찾은 뒤 잠그고 보니 점주가 확정했으면 고치지 않고 새 초안을 만든다")
    void draftConfirmedMeanwhile_createsNew() {
        given(repo.lockSupplier(10L)).willReturn(true);
        given(repo.findOpenDraftId(10L)).willReturn(Optional.of(55L));
        given(poRepo.findStatusForUpdate(55L)).willReturn(Optional.of(PurchaseOrderStatus.CONFIRMED));
        given(purchaseOrderService.create(any())).willReturn(po(56L));
        given(repo.insertPlan(any(), any(), any(), any())).willReturn(9L);

        RunResult r = writer.save(plan(3, 0), TODAY);

        assertThat(r.action()).isEqualTo("CREATED");
        assertThat(r.purchaseOrderId()).isEqualTo(56L);
        verify(purchaseOrderService, never()).update(anyLong(), any());
    }

    @Test
    @DisplayName("시킬 양이 없으면 초안은 건드리지 않고 계산 기록만 남긴다")
    void nothingToOrder() {
        given(repo.lockSupplier(10L)).willReturn(true);
        given(repo.insertPlan(any(), any(), any(), any())).willReturn(9L);

        assertThat(writer.save(plan(0, 0), TODAY).action()).isEqualTo("NO_ORDER");
        verify(repo, never()).findOpenDraftId(any());
        verify(repo).insertPlan(eq(null), eq(10L), eq(2L), eq("full"));
    }

    private static PurchaseOrderResponse po(long id) {
        return new PurchaseOrderResponse(id, 10L, "서울우유", "DRAFT", "초안", null, null, 0, null, null, null, List.of(), List.of());
    }
}
