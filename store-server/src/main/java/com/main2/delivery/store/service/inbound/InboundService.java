package com.main2.delivery.store.service.inbound;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.common.exception.CommonErrorCode;
import com.main2.delivery.store.dto.inbound.InboundCreateRequest;
import com.main2.delivery.store.dto.inbound.InboundPageResponse;
import com.main2.delivery.store.dto.inbound.InboundResponse;
import com.main2.delivery.store.dto.inbound.InboundSummaryResponse;
import com.main2.delivery.store.exception.StoreErrorCode;
import com.main2.delivery.store.repository.IngredientRepository;
import com.main2.delivery.store.repository.InboundRepository;
import com.main2.delivery.store.repository.InboundRow;
import com.main2.delivery.store.repository.InboundSearch;
import com.main2.delivery.store.repository.StockLedgerEntry;
import com.main2.delivery.store.repository.StockLedgerRepository;
import com.main2.delivery.store.repository.SupplierRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class InboundService {
    private final InboundRepository inboundRepository;
    private final IngredientRepository ingredientRepository;
    private final SupplierRepository supplierRepository;
    private final StockLedgerRepository stockLedgerRepository;

    // [목적] 직접 입고 (발주서 없이)
    //  requestId(멱등 키): 같은 번호가 또 오면 새로 입고하지 않고 그때 만든 입고를 돌려줌
    //    입고 저장(INSERT)이 재고를 건드리기 전 맨 처음 쓰기라서, 거기서 UNIQUE 에 걸리면 아무것도 바뀌지 않은 상태
    //    동시에 두 번 오면 두 번째 INSERT 가 첫 번째 커밋까지 기다렸다가 UNIQUE 에 걸림 (주문 이벤트 차감과 같은 원리)
    //    먼저 조회하지 않는 이유: 두 요청이 동시에 "없음"을 잠금 조회하고 둘 다 INSERT 하면 서로의 잠금을 기다리는 교착 상태가 됨
    @Transactional
    public InboundResponse create(InboundCreateRequest req, String requestId){
        if (req.supplierId() != null && !supplierRepository.existsForShare(req.supplierId())){
            throw new BusinessException(StoreErrorCode.SUPPLIER_NOT_FOUND);
        }
        List<InboundLine> lines = req.items().stream()
                .map(it -> new InboundLine(it.ingredientId(), it.quantity(), it.amount(), null))
                .toList();

        Long inboundId;
        try{
            inboundId = record(req.supplierId(), null, req.receivedAt(), blankToNull(req.memo()), lines, requestId);
        } catch (DuplicateKeyException e){
            if (requestId == null){
                throw e;
            }
            InboundRepository.RequestedInbound done = inboundRepository.findByRequestId(requestId).orElseThrow(() -> e);
            if (done.purchaseOrderId() != null){
                throw new BusinessException(StoreErrorCode.IDEMPOTENCY_KEY_REUSED);   // 같은 번호가 발주서 입고에 쓰였음
            }
            return getInbound(done.inboundId());
        }
        return getInbound(inboundId);
    }

    // [목적] 입고 처리 본체 (직접 입고·발주서 입고 공통). 반드시 호출하는 쪽 트랜잭션 안에서 부른다
    //   purchaseOrderId : 발주서로 받은 입고면 그 번호, 직접 입고는 null
    //   1. 같은 재료 두 줄이면 400
    //   2. 송장(inbound) 저장, 합계 = 품목 금액 합
    //   3. 재료 번호 순으로: 재고 += 수량 (원자적 UPDATE) → 바뀐 수량 읽기 → 품목 저장 → 원장 INBOUND
    //      번호 순으로 잠그는 이유: 두 입고가 같은 재료들을 서로 다른 순서로 잠그면 서로 기다리다 데드락
    //   하나라도 실패하면(삭제된 재료 등) 예외 → 트랜잭션 전체 롤백 (재고·원장·송장 모두 없던 일)
    @Transactional
    //   requestId       : 멱등 키 (없으면 null). 같은 번호가 이미 있으면 입고 저장에서 DuplicateKeyException (아직 아무것도 안 바뀐 상태)
    public Long record(Long supplierId, Long purchaseOrderId, LocalDateTime receivedAt, String memo, List<InboundLine> lines,
                       String requestId){
        Set<Long> seen = new HashSet<>();
        for (InboundLine line : lines){
            if (!seen.add(line.ingredientId())){
                throw new BusinessException(StoreErrorCode.ITEM_INGREDIENT_DUPLICATED);
            }
        }

        long total = lines.stream().mapToLong(InboundLine::amount).reduce(0L, Math::addExact);
        Long inboundId = inboundRepository.save(supplierId, purchaseOrderId, total, memo,
                receivedAt == null ? LocalDateTime.now() : receivedAt, requestId);

        List<InboundLine> sorted = lines.stream().sorted(Comparator.comparing(InboundLine::ingredientId)).toList();
        for (InboundLine line : sorted){
            if (ingredientRepository.addStock(line.ingredientId(), line.quantity()) == 0){
                throw new BusinessException(StoreErrorCode.INGREDIENT_NOT_FOUND);
            }
            long stockAfter = ingredientRepository.findStockForUpdate(line.ingredientId())
                    .orElseThrow(() -> new BusinessException(StoreErrorCode.INGREDIENT_NOT_FOUND));

            inboundRepository.saveItem(inboundId, line.ingredientId(), line.quantity(), line.amount(), line.purchaseOrderItemId());
            stockLedgerRepository.insert(StockLedgerEntry.inbound(line.ingredientId(), line.quantity(), stockAfter, inboundId));
        }
        return inboundId;
    }

    public InboundResponse getInbound(Long inboundId){
        InboundRow row = inboundRepository.findById(inboundId)
                .orElseThrow(() -> new BusinessException(StoreErrorCode.INBOUND_NOT_FOUND));
        return InboundResponse.of(row, inboundRepository.findItems(inboundId));
    }

    // [목적] 입고 목록. 원장 조회와 같은 방식 (size+1 개 가져와서 다음 화면 여부 판단)
    public InboundPageResponse getInbounds(Long supplierId, LocalDate from, LocalDate to, Long before, int size){
        if (from != null && to != null && from.isAfter(to)){
            throw new BusinessException(CommonErrorCode.COMMON_INVALID_INPUT, "시작일이 종료일보다 늦습니다.");
        }
        List<InboundRow> rows = inboundRepository.search(new InboundSearch(
                supplierId,
                from == null ? null : from.atStartOfDay(),
                to == null ? null : to.plusDays(1).atStartOfDay(),
                before,
                size + 1));

        boolean hasNext = rows.size() > size;
        List<InboundRow> page = hasNext ? rows.subList(0, size) : rows;
        Long nextCursor = hasNext ? page.get(page.size() - 1).inboundId() : null;
        return new InboundPageResponse(page.stream().map(InboundSummaryResponse::from).toList(), nextCursor);
    }

    private static String blankToNull(String value){
        return value == null || value.isBlank() ? null : value.strip();
    }
}
