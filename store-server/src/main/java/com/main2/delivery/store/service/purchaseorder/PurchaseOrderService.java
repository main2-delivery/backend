package com.main2.delivery.store.service.purchaseorder;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.store.dto.inbound.InboundSummaryResponse;
import com.main2.delivery.store.dto.purchaseorder.PurchaseOrderCreateRequest;
import com.main2.delivery.store.dto.purchaseorder.PurchaseOrderItemRequest;
import com.main2.delivery.store.dto.purchaseorder.PurchaseOrderItemResponse;
import com.main2.delivery.store.dto.purchaseorder.PurchaseOrderPageResponse;
import com.main2.delivery.store.dto.purchaseorder.PurchaseOrderReceiveRequest;
import com.main2.delivery.store.dto.purchaseorder.PurchaseOrderResponse;
import com.main2.delivery.store.dto.purchaseorder.PurchaseOrderSummaryResponse;
import com.main2.delivery.store.dto.purchaseorder.PurchaseOrderUpdateRequest;
import com.main2.delivery.store.dto.purchaseorder.ReceiveItemRequest;
import com.main2.delivery.store.exception.StoreErrorCode;
import com.main2.delivery.store.repository.InboundRepository;
import com.main2.delivery.store.repository.IngredientSupplierRepository;
import com.main2.delivery.store.repository.IngredientSupplierRow;
import com.main2.delivery.store.repository.PurchaseOrderItemEntry;
import com.main2.delivery.store.repository.PurchaseOrderItemRow;
import com.main2.delivery.store.repository.PurchaseOrderRepository;
import com.main2.delivery.store.repository.PurchaseOrderRow;
import com.main2.delivery.store.repository.PurchaseOrderSearch;
import com.main2.delivery.store.repository.SupplierRepository;
import com.main2.delivery.store.service.inbound.InboundLine;
import com.main2.delivery.store.service.autoorder.AutoOrderCheckEvent;
import com.main2.delivery.store.service.inbound.InboundService;
import com.main2.delivery.store.tenant.CurrentTenant;
import com.main2.delivery.store.tenant.TenantContext;

import lombok.RequiredArgsConstructor;

// [목적] 발주서. 상태를 바꾸는 작업(수정·확정·취소·입고)은 모두 먼저 발주서 행을 잠근 뒤(FOR UPDATE) 상태를 확인한다
//        → 취소와 입고가 동시에 와도 한쪽이 끝난 뒤의 상태로 판단해서 "취소됐는데 입고됨" 같은 일이 없음
//        잠그는 순서: 거래처가 필요하면 거래처(공유) → 발주서. 자동 발주 저장(AutoOrderWriter)도 거래처 → 발주서 순서라 서로 엇갈려 기다리지 않음
@Service
@RequiredArgsConstructor
public class PurchaseOrderService {
    private final PurchaseOrderRepository purchaseOrderRepository;
    private final SupplierRepository supplierRepository;
    private final IngredientSupplierRepository ingredientSupplierRepository;
    private final InboundRepository inboundRepository;
    private final InboundService inboundService;
    private final ApplicationEventPublisher eventPublisher;

    // [목적] 발주서 초안. 품목마다 이 거래처와의 연결에서 포장·가격을 복사
    @Transactional
    public PurchaseOrderResponse create(PurchaseOrderCreateRequest req){
        if (!supplierRepository.existsForShare(req.supplierId())){
            throw new BusinessException(StoreErrorCode.SUPPLIER_NOT_FOUND);
        }
        List<PurchaseOrderItemEntry> items = buildItems(req.supplierId(), req.items());

        Long id = purchaseOrderRepository.save(req.supplierId(), req.expectedDate(), blankToNull(req.memo()), total(items));
        for (PurchaseOrderItemEntry item : items){
            purchaseOrderRepository.saveItem(id, item);
        }
        return getPurchaseOrder(id);
    }

    // [목적] 초안 수정 (날짜·메모·품목 전체 교체). 가격도 지금 연결 값으로 다시 복사
    @Transactional
    public PurchaseOrderResponse update(Long purchaseOrderId, PurchaseOrderUpdateRequest req){
        PurchaseOrderStatus status = lockStatus(purchaseOrderId);
        if (!status.isEditable()){
            throw new BusinessException(StoreErrorCode.PURCHASE_ORDER_INVALID_STATUS, "초안 상태에서만 수정할 수 있습니다.");
        }
        Long supplierId = find(purchaseOrderId).supplierId();
        List<PurchaseOrderItemEntry> items = buildItems(supplierId, req.items());

        purchaseOrderRepository.deleteItems(purchaseOrderId);
        for (PurchaseOrderItemEntry item : items){
            purchaseOrderRepository.saveItem(purchaseOrderId, item);
        }
        purchaseOrderRepository.updateDraft(purchaseOrderId, req.expectedDate(), blankToNull(req.memo()), total(items));
        return getPurchaseOrder(purchaseOrderId);
    }

    // [목적] 점주 확정 (DRAFT → CONFIRMED). 이후 품목 수정 불가. 거래처가 삭제됐으면 확정할 수 없음
    @Transactional
    public PurchaseOrderResponse confirm(Long purchaseOrderId){
        // 거래처를 먼저 (발주서의 거래처는 바뀌지 않으므로 잠그기 전에 읽어도 됨) → 그다음 발주서 잠금
        if (!supplierRepository.existsForShare(find(purchaseOrderId).supplierId())){
            throw new BusinessException(StoreErrorCode.SUPPLIER_NOT_FOUND);
        }
        PurchaseOrderStatus status = lockStatus(purchaseOrderId);
        if (status != PurchaseOrderStatus.DRAFT){
            throw new BusinessException(StoreErrorCode.PURCHASE_ORDER_INVALID_STATUS, "초안 상태에서만 확정할 수 있습니다.");
        }
        purchaseOrderRepository.confirm(purchaseOrderId);
        return getPurchaseOrder(purchaseOrderId);
    }

    // [목적] 취소. 하나라도 받았으면 불가 (이미 재고·원장에 반영돼서)
    @Transactional
    public PurchaseOrderResponse cancel(Long purchaseOrderId){
        PurchaseOrderStatus status = lockStatus(purchaseOrderId);
        if (!status.canCancel()){
            throw new BusinessException(StoreErrorCode.PURCHASE_ORDER_INVALID_STATUS, "입고가 시작됐거나 이미 끝난 발주서는 취소할 수 없습니다.");
        }
        purchaseOrderRepository.cancel(purchaseOrderId);
        if (status == PurchaseOrderStatus.CONFIRMED){
            // 확정 발주서 취소 = 오고 있던 양이 사라짐 → 그 재료들이 안전재고 밑이 됐을 수 있음 (DUDU-42)
            List<Long> ingredientIds = purchaseOrderRepository.findItems(purchaseOrderId).stream()
                    .map(PurchaseOrderItemRow::ingredientId).toList();
            CurrentTenant tenant = TenantContext.get();
            eventPublisher.publishEvent(new AutoOrderCheckEvent(tenant.storeId(), tenant.schemaName(), ingredientIds));
        }
        return getPurchaseOrder(purchaseOrderId);
    }

    // [목적] 발주서로 입고 (한 트랜잭션)
    //   1. 발주서 잠금 → 입고할 수 있는 상태인지
    //   2. 요청 품목이 이 발주서의 품목인지
    //   3. 직접 입고와 같은 처리(InboundService.record)로 재고 += , 원장 INBOUND, 송장 저장 (발주서 번호 연결)
    //   4. 품목별 받은 양 += → 모든 품목이 주문량 이상이면 RECEIVED, 아니면 PARTIALLY_RECEIVED
    //   requestId(멱등 키): 발주서를 잠근 뒤 이 번호로 만든 입고가 있으면 다시 입고하지 않고 지금 발주서를 돌려줌
    //     같은 요청 두 개는 발주서 잠금에서 한 줄로 서므로, 두 번째는 첫 번째 커밋 뒤에 이 확인에서 걸림
    //     (일부만 받은 발주서는 두 번째도 "입고할 수 있는 상태"라서 상태 확인만으로는 못 막음)
    @Transactional
    public PurchaseOrderResponse receive(Long purchaseOrderId, PurchaseOrderReceiveRequest req, String requestId){
        PurchaseOrderStatus status = lockStatus(purchaseOrderId);
        if (requestId != null){
            var done = inboundRepository.findByRequestId(requestId);
            if (done.isPresent()){
                if (!purchaseOrderId.equals(done.get().purchaseOrderId())){
                    throw new BusinessException(StoreErrorCode.IDEMPOTENCY_KEY_REUSED);
                }
                return getPurchaseOrder(purchaseOrderId);
            }
        }
        if (!status.canReceive()){
            throw new BusinessException(StoreErrorCode.PURCHASE_ORDER_INVALID_STATUS, "확정된 발주서만 입고할 수 있습니다.");
        }
        PurchaseOrderRow order = find(purchaseOrderId);
        Map<Long, PurchaseOrderItemRow> itemsById = purchaseOrderRepository.findItems(purchaseOrderId).stream()
                .collect(Collectors.toMap(PurchaseOrderItemRow::purchaseOrderItemId, Function.identity()));

        List<InboundLine> lines = new ArrayList<>();
        for (ReceiveItemRequest it : req.items()){
            PurchaseOrderItemRow item = itemsById.get(it.purchaseOrderItemId());
            if (item == null){
                throw new BusinessException(StoreErrorCode.PURCHASE_ORDER_ITEM_MISMATCH);
            }
            lines.add(new InboundLine(item.ingredientId(), it.quantity(), it.amount(), item.purchaseOrderItemId()));
        }

        try{
            inboundService.record(order.supplierId(), purchaseOrderId, req.receivedAt(), blankToNull(req.memo()), lines, requestId);
        } catch (DuplicateKeyException e){
            throw new BusinessException(StoreErrorCode.IDEMPOTENCY_KEY_REUSED);   // 같은 번호가 그 사이 다른 입고에 쓰임
        }

        for (InboundLine line : lines){
            purchaseOrderRepository.addReceivedQty(line.purchaseOrderItemId(), line.quantity());
        }
        boolean allReceived = purchaseOrderRepository.findItems(purchaseOrderId).stream()
                .allMatch(i -> i.receivedQty() >= i.orderedQty());
        purchaseOrderRepository.updateStatus(purchaseOrderId,
                allReceived ? PurchaseOrderStatus.RECEIVED : PurchaseOrderStatus.PARTIALLY_RECEIVED);

        return getPurchaseOrder(purchaseOrderId);
    }

    public PurchaseOrderResponse getPurchaseOrder(Long purchaseOrderId){
        PurchaseOrderRow row = find(purchaseOrderId);
        List<PurchaseOrderItemResponse> items = purchaseOrderRepository.findItems(purchaseOrderId).stream()
                .map(PurchaseOrderItemResponse::from)
                .toList();
        List<InboundSummaryResponse> inbounds = inboundRepository.findByPurchaseOrder(purchaseOrderId).stream()
                .map(InboundSummaryResponse::from)
                .toList();
        return PurchaseOrderResponse.of(row, items, inbounds);
    }

    // [목적] 발주서 목록 (원장·입고 목록과 같은 커서 방식)
    public PurchaseOrderPageResponse getPurchaseOrders(PurchaseOrderStatus status, Long supplierId, Long before, int size){
        List<PurchaseOrderRow> rows = purchaseOrderRepository.search(new PurchaseOrderSearch(status, supplierId, before, size + 1));

        boolean hasNext = rows.size() > size;
        List<PurchaseOrderRow> page = hasNext ? rows.subList(0, size) : rows;
        Long nextCursor = hasNext ? page.get(page.size() - 1).purchaseOrderId() : null;
        return new PurchaseOrderPageResponse(page.stream().map(PurchaseOrderSummaryResponse::from).toList(), nextCursor);
    }

    // [목적] 요청 품목 → 저장할 품목. 같은 재료 두 줄이면 400, 이 거래처와 연결 안 된 재료면 400
    private List<PurchaseOrderItemEntry> buildItems(Long supplierId, List<PurchaseOrderItemRequest> requests){
        Set<Long> seen = new HashSet<>();
        List<PurchaseOrderItemEntry> items = new ArrayList<>();
        for (PurchaseOrderItemRequest req : requests){
            if (!seen.add(req.ingredientId())){
                throw new BusinessException(StoreErrorCode.ITEM_INGREDIENT_DUPLICATED);
            }
            IngredientSupplierRow link = ingredientSupplierRepository.findByIngredientAndSupplier(req.ingredientId(), supplierId)
                    .orElseThrow(() -> new BusinessException(StoreErrorCode.PURCHASE_ORDER_ITEM_NOT_SUPPLIED));

            long packCount = req.packCount();
            items.add(new PurchaseOrderItemEntry(req.ingredientId(), link.packName(), link.packQty(), link.packPrice(),
                    packCount, Math.multiplyExact(link.packQty(), packCount)));
        }
        return items;
    }

    private static long total(List<PurchaseOrderItemEntry> items){
        return items.stream().mapToLong(PurchaseOrderItemEntry::lineAmount).reduce(0L, Math::addExact);
    }

    private PurchaseOrderStatus lockStatus(Long purchaseOrderId){
        return purchaseOrderRepository.findStatusForUpdate(purchaseOrderId)
                .orElseThrow(() -> new BusinessException(StoreErrorCode.PURCHASE_ORDER_NOT_FOUND));
    }

    private PurchaseOrderRow find(Long purchaseOrderId){
        return purchaseOrderRepository.findById(purchaseOrderId)
                .orElseThrow(() -> new BusinessException(StoreErrorCode.PURCHASE_ORDER_NOT_FOUND));
    }

    private static String blankToNull(String value){
        return value == null || value.isBlank() ? null : value.strip();
    }
}
