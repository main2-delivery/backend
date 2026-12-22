package com.main2.delivery.store.service.ledger;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.common.exception.CommonErrorCode;
import com.main2.delivery.store.dto.ledger.AdjustReasonResponse;
import com.main2.delivery.store.dto.ledger.AdjustRequest;
import com.main2.delivery.store.dto.ledger.AdjustResponse;
import com.main2.delivery.store.dto.ledger.LedgerEntryResponse;
import com.main2.delivery.store.dto.ledger.LedgerPageResponse;
import com.main2.delivery.store.exception.StoreErrorCode;
import com.main2.delivery.store.repository.IngredientRepository;
import com.main2.delivery.store.repository.LedgerRow;
import com.main2.delivery.store.repository.LedgerSearch;
import com.main2.delivery.store.repository.StockLedgerEntry;
import com.main2.delivery.store.repository.StockLedgerRepository;
import com.main2.delivery.store.service.correction.StocktakeIntervalRecorder;
import com.main2.delivery.store.service.correction.StocktakeSavedEvent;
import com.main2.delivery.store.tenant.CurrentTenant;
import com.main2.delivery.store.tenant.TenantContext;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class StockLedgerService {
    private final IngredientRepository ingredientRepository;
    private final StockLedgerRepository stockLedgerRepository;
    private final StocktakeIntervalRecorder stocktakeIntervalRecorder;
    private final ApplicationEventPublisher eventPublisher;

    // [목적] 조정: 잠그고 읽기 -> 차이 계산 -> 수량 변경 -> 원장 기록 (한 트랜잭션)
    //      차이가 0이어도 기록 ("이날 세어 봤고 맞았다"는 실사 기록)
    //      실사(STOCKTAKE)면 직전 실사부터의 구간을 요약해 저장하고, 커밋 후 보정 계산을 시작하라는 신호를 냄 (DUDU-65)
    @Transactional
    public AdjustResponse adjust(Long ingredientId, AdjustRequest req){
        Long current = ingredientRepository.findStockForUpdate(ingredientId)
                        .orElseThrow(() -> new BusinessException(StoreErrorCode.INGREDIENT_NOT_FOUND));

        long actual = req.actualStock();
        long delta = actual - current;

        ingredientRepository.updateStock(ingredientId, actual);
        Long ledgerId = stockLedgerRepository.insertReturningId(StockLedgerEntry.adjust(ingredientId, delta, actual, req.reason()));

        if (req.reason() == AdjustReason.STOCKTAKE){
            stocktakeIntervalRecorder.record(ingredientId, ledgerId);
            CurrentTenant tenant = TenantContext.get();
            eventPublisher.publishEvent(new StocktakeSavedEvent(tenant.storeId(), tenant.schemaName(), ingredientId));
        }

        return new AdjustResponse(ingredientId, delta, actual, req.reason());
    }

    // [목적] 화면 드롭다운용 사유 목록
    public List<AdjustReasonResponse> getAdjustReasons(){
        return Arrays.stream(AdjustReason.values())
                .map(r -> new AdjustReasonResponse(r.name(), r.getLabel()))
                .toList();
    }

    // [목적] 이력 조회. size보다 1개 더 가져와서 "다음이 있는지" 판단 (개수를 따로 세지 않음)
    public LedgerPageResponse getLedger (Long ingredientId, LedgerType type,
                                        LocalDate from, LocalDate to, Long before, int size
    ){
        if (from != null && to != null && from.isAfter(to)){
            throw new BusinessException(CommonErrorCode.COMMON_INVALID_INPUT, "시작일이 종료일보다 늦습니다.");
        }

        LedgerSearch search = new LedgerSearch(
            ingredientId,
            type,
            from == null ? null : from.atStartOfDay(),
            to == null ? null : to.plusDays(1).atStartOfDay(),

            before,
            size + 1
        );

        List<LedgerRow> rows = stockLedgerRepository.search(search);

        boolean hasNext = rows.size() > size;
        List<LedgerRow> page = hasNext ? rows.subList(0, size) : rows;
        Long nextCursor = hasNext ? page.get(page.size() - 1).ledgerId() : null;

        return new LedgerPageResponse(
            page.stream().map(LedgerEntryResponse::from).toList(),
            nextCursor
        );
    }
}
