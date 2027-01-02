package com.main2.delivery.store.service.ledger;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.common.exception.CommonErrorCode;
import com.main2.delivery.store.dto.ledger.AdjustReasonResponse;
import com.main2.delivery.store.service.autoorder.AutoOrderCheckEvent;
import com.main2.delivery.store.dto.ledger.AdjustRequest;
import com.main2.delivery.store.dto.ledger.AdjustResponse;
import com.main2.delivery.store.dto.ledger.LedgerEntryResponse;
import com.main2.delivery.store.dto.ledger.LedgerPageResponse;
import com.main2.delivery.store.dto.ledger.LedgerPeriodResponse;
import com.main2.delivery.store.dto.ledger.TodayUsageResponse;
import com.main2.delivery.store.exception.StoreErrorCode;
import com.main2.delivery.store.repository.IngredientRepository;
import com.main2.delivery.store.repository.IngredientRepository.StockLevel;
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
    //      requestId(멱등 키): 재료를 잠근 뒤 이 번호로 한 조정이 있으면 다시 하지 않고 그 결과를 돌려줌
    //        같은 요청 두 개는 재료 잠금에서 한 줄로 서므로 두 번째는 여기서 걸림 → 원장·실사 구간이 한 번만 생김
    @Transactional
    public AdjustResponse adjust(Long ingredientId, AdjustRequest req, String requestId){
        StockLevel level = ingredientRepository.findLevelForUpdate(ingredientId)
                        .orElseThrow(() -> new BusinessException(StoreErrorCode.INGREDIENT_NOT_FOUND));
        if (requestId != null){
            var done = stockLedgerRepository.findAdjustByRequestId(requestId);
            if (done.isPresent()){
                if (!ingredientId.equals(done.get().ingredientId())){
                    throw new BusinessException(StoreErrorCode.IDEMPOTENCY_KEY_REUSED);
                }
                return new AdjustResponse(ingredientId, done.get().delta(), done.get().stockAfter(),
                        AdjustReason.valueOf(done.get().reason()));
            }
        }
        long current = level.stock();

        long actual = req.actualStock();
        long delta = actual - current;

        ingredientRepository.updateStock(ingredientId, actual);
        Long ledgerId;
        try{
            ledgerId = stockLedgerRepository.insertReturningId(StockLedgerEntry.adjust(ingredientId, delta, actual, req.reason()), requestId);
        } catch (DuplicateKeyException e){
            throw new BusinessException(StoreErrorCode.IDEMPOTENCY_KEY_REUSED);   // 같은 번호가 그 사이 다른 재료 조정에 쓰임
        }

        CurrentTenant tenant = TenantContext.get();
        if (req.reason() == AdjustReason.STOCKTAKE){
            stocktakeIntervalRecorder.record(ingredientId, ledgerId);
            eventPublisher.publishEvent(new StocktakeSavedEvent(tenant.storeId(), tenant.schemaName(), ingredientId));
        }
        if (StockLevel.crossedBelow(current, actual, level.safetyStock())){
            // 안전재고 위에서 밑으로 떨어졌으면 커밋 뒤 자동 발주 확인 (DUDU-42)
            eventPublisher.publishEvent(new AutoOrderCheckEvent(tenant.storeId(), tenant.schemaName(), List.of(ingredientId)));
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

    // 기간 원장 한 번에 주는 최대 줄 수. 넘으면 잘라서 주고 truncated 로 알림
    static final int PERIOD_LIMIT = 500;

    // [목적] 기간 원장 (장부형). 기간 안 기록을 오래된 순으로 전부(최대 500줄) 주고,
    //      재료를 골랐으면 기초(from 직전 재고)·기말(to 끝 시점 재고)도 같이 줌
    //      기말은 잘린 목록의 마지막 줄이 아니라 따로 구함 (잘려도, 종류 필터가 있어도 실제 재고)
    public LedgerPeriodResponse getLedgerPeriod(Long ingredientId, LedgerType type, LocalDate from, LocalDate to){
        if (from.isAfter(to)){
            throw new BusinessException(CommonErrorCode.COMMON_INVALID_INPUT, "시작일이 종료일보다 늦습니다.");
        }
        LocalDateTime start = from.atStartOfDay();
        LocalDateTime end = to.plusDays(1).atStartOfDay();

        List<LedgerRow> rows = stockLedgerRepository.searchOldestFirst(
                new LedgerSearch(ingredientId, type, start, end, null, PERIOD_LIMIT + 1));
        boolean truncated = rows.size() > PERIOD_LIMIT;
        List<LedgerRow> page = truncated ? rows.subList(0, PERIOD_LIMIT) : rows;

        Long opening = null;
        Long closing = null;
        if (ingredientId != null){
            opening = stockLedgerRepository.findStockBefore(ingredientId, start).orElse(0L);
            closing = stockLedgerRepository.findStockBefore(ingredientId, end).orElse(0L);
        }

        return new LedgerPeriodResponse(opening, closing,
                page.stream().map(LedgerEntryResponse::from).toList(), truncated);
    }

    // [목적] 오늘 주문 차감 요약 (재고 현황의 '오늘 자동 차감'·'오늘 사용')
    public TodayUsageResponse getTodayUsage(){
        LocalDateTime start = LocalDate.now().atStartOfDay();
        LocalDateTime end = start.plusDays(1);
        return new TodayUsageResponse(
                stockLedgerRepository.countDeductedOrders(start, end),
                stockLedgerRepository.sumOrderUsage(start, end));
    }
}
