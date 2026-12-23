package com.main2.delivery.customer.service.timedeal;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.common.exception.CommonErrorCode;
import com.main2.delivery.core.entity.MenuEntity;
import com.main2.delivery.core.entity.OrderEntity;
import com.main2.delivery.core.entity.StoreEntity;
import com.main2.delivery.core.entity.TimeDealEntity;
import com.main2.delivery.core.entity.UserAddressEntity;
import com.main2.delivery.core.geo.GeoHash;
import com.main2.delivery.customer.dto.store.StoreListResponse;
import com.main2.delivery.customer.dto.timedeal.TimeDealCreateRequest;
import com.main2.delivery.customer.dto.timedeal.TimeDealResponse;
import com.main2.delivery.customer.exception.TimeDealErrorCode;
import com.main2.delivery.customer.repository.address.UserAddressRepository;
import com.main2.delivery.customer.repository.order.OrderRepository;
import com.main2.delivery.customer.repository.store.StoreRepository;
import com.main2.delivery.customer.repository.timedeal.TimeDealRepository;
import com.main2.delivery.customer.repository.timedeal.TimeDealStockRedisRepository;
import com.main2.delivery.customer.service.deliveryfee.DeliveryFeeQuote;
import com.main2.delivery.customer.service.deliveryfee.DynamicDeliveryFeeService;
import com.main2.delivery.customer.util.DistanceUtils;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// 타임딜 선착순 반값 (DUDU-113)
// 주문서에서 할인액 계산(discountFor) → 결제 승인 직전 선착순 차감(claim) → 승인 실패면 되돌림(rollback)
// 접수 전 고객 취소면 되돌림(releaseOnCancel), 가게 거절은 되돌리지 않음(recordReject)
@Slf4j
@Service
@RequiredArgsConstructor
public class TimeDealService {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final int DEFAULT_RADIUS_M = 3000;
    // 시연 버튼으로 만드는 타임딜 (성결대 근처에 아웃닭 범계점·산본역점이 있음)
    private static final String DEMO_BRAND = "아웃닭";
    private static final String DEMO_MENU = "순살 양념치킨";
    private static final int DEMO_MINUTES = 30;

    private final TimeDealRepository timeDealRepository;
    private final TimeDealStockRedisRepository stockRepository;
    private final StoreRepository storeRepository;
    private final UserAddressRepository addressRepository;
    private final OrderRepository orderRepository;
    private final DynamicDeliveryFeeService dynamicDeliveryFeeService;

    // [1] 타임딜 등록 (관리자) → 번호
    @Transactional
    public Long create(TimeDealCreateRequest req) {
        checkCreate(req);
        // 한 번에 하나만 열림
        if (timeDealRepository.countOverlap(req.getStartsAt(), req.getEndsAt()) > 0) {
            throw new BusinessException(TimeDealErrorCode.TIMEDEAL_PERIOD_OVERLAP);
        }
        TimeDealEntity deal = timeDealRepository.save(TimeDealEntity.builder()
                .brandKeyword(req.getBrandKeyword().trim())
                .menuKeyword(req.getMenuKeyword().trim())
                .discountPercent(req.getDiscountPercent())
                .totalQuantity(req.getTotalQuantity())
                .startsAt(req.getStartsAt())
                .endsAt(req.getEndsAt())
                .build());
        stockRepository.reset(deal.getId(), deal.getTotalQuantity());
        return deal.getId();
    }

    // [2] 지금 보여 줄 타임딜 (진행 중이거나 다음 예정, 없으면 null)
    @Transactional(readOnly = true)
    public TimeDealResponse findCurrent() {
        LocalDateTime now = LocalDateTime.now(SEOUL);
        Optional<TimeDealEntity> found = timeDealRepository.findFirstByEndsAtAfterOrderByStartsAtAsc(now);
        if (found.isEmpty()) {
            return null;
        }
        TimeDealEntity deal = found.get();
        String status;
        if (now.isBefore(deal.getStartsAt())) {
            status = "WAITING";
        } else if (stockRepository.isSoldOut(deal.getId())) {
            status = "SOLD_OUT";
        } else {
            status = "OPEN";
        }
        return new TimeDealResponse(deal, status);
    }

    // [2-1] 시연 버튼: 지금부터 30분 동안 아웃닭 순살 양념치킨 반값 (앱 홈 [T] 버튼)
    // 진행 중이거나 곧 시작할 타임딜이 있으면 새로 만들지 않고 그걸 그대로 돌려줌 (한 번에 하나만)
    @Transactional
    public TimeDealResponse startDemo() {
        LocalDateTime now = LocalDateTime.now(SEOUL).withNano(0);
        LocalDateTime end = now.plusMinutes(DEMO_MINUTES);
        if (timeDealRepository.countOverlap(now, end) > 0) {
            return findCurrent();
        }
        TimeDealCreateRequest req = new TimeDealCreateRequest();
        req.setBrandKeyword(DEMO_BRAND);
        req.setMenuKeyword(DEMO_MENU);
        req.setDiscountPercent(50);
        req.setTotalQuantity(300);
        req.setStartsAt(now);
        req.setEndsAt(end);
        create(req);
        return findCurrent();
    }

    // [3] 타임딜 브랜드 가게 중 내 기본 주소로 배달 가능한 곳 (가까운 순, DUDU-38 Geohash 재사용)
    @Transactional(readOnly = true)
    public List<StoreListResponse> findStores(Long userId, Long dealId) {
        TimeDealEntity deal = findDeal(dealId);
        UserAddressEntity home = addressRepository.findByUserIdAndDefaultAddressTrue(userId)
                .orElseThrow(() -> new BusinessException(CommonErrorCode.COMMON_INVALID_INPUT,
                        "기본 배달 주소를 먼저 설정해 주세요"));
        double myLat = home.getLat().doubleValue();
        double myLng = home.getLng().doubleValue();

        Integer maxRadius = storeRepository.findMaxDeliveryRadius();
        int searchRangeM = DEFAULT_RADIUS_M;
        if (maxRadius != null) {
            searchRangeM = maxRadius;
        }
        double latRange = searchRangeM / 111000.0;
        double lngRange = searchRangeM / (111000.0 * Math.cos(Math.toRadians(myLat)));
        List<String> cells = GeoHash.cellsCovering(
                myLat - latRange, myLat + latRange, myLng - lngRange, myLng + lngRange,
                GeoHash.STORE_PRECISION);

        // 칸 안 후보 중 이 브랜드 + 배달 반경 안만
        List<StoreListResponse> result = new ArrayList<>();
        List<StoreEntity> matched = new ArrayList<>();
        for (StoreEntity store : storeRepository.findInCells(cells, null)) {
            if (!deal.matchesStore(store)) {
                continue;
            }
            double distance = DistanceUtils.meters(myLat, myLng,
                    store.getLat().doubleValue(), store.getLng().doubleValue());
            if (distance <= store.getDeliveryRadiusM()) {
                matched.add(store);
                result.add(new StoreListResponse(store, (int) Math.round(distance)));
            }
        }
        result.sort(Comparator.comparingInt(StoreListResponse::getDistanceM));

        if (!matched.isEmpty()) {
            Map<Long, DeliveryFeeQuote> quotes = dynamicDeliveryFeeService.quoteAll(matched);
            for (StoreListResponse item : result) {
                item.applyDeliveryFee(quotes.get(item.getStoreId()));
            }
        }
        return result;
    }

    // [4] 주문 만들 때 타임딜 할인액 (대상 메뉴 1개만 할인). 최종 선착순 판정은 결제 승인 직전
    @Transactional(readOnly = true)
    public int discountFor(Long dealId, Long userId, StoreEntity store, List<MenuEntity> menus) {
        TimeDealEntity deal = findDeal(dealId);
        if (!deal.isOpen(LocalDateTime.now(SEOUL))) {
            throw new BusinessException(TimeDealErrorCode.TIMEDEAL_NOT_OPEN);
        }
        if (!deal.matchesStore(store)) {
            throw new BusinessException(TimeDealErrorCode.TIMEDEAL_NOT_TARGET);
        }
        MenuEntity target = null;
        for (MenuEntity menu : menus) {
            if (deal.matchesMenu(menu)) {
                target = menu;
                break;
            }
        }
        if (target == null) {
            throw new BusinessException(TimeDealErrorCode.TIMEDEAL_NOT_TARGET);
        }
        // 미리 막을 수 있는 건 주문서에서 막음 (결제창까지 가서 실패하지 않게)
        if (stockRepository.hasBought(dealId, userId)) {
            throw new BusinessException(TimeDealErrorCode.TIMEDEAL_ALREADY_BOUGHT);
        }
        if (stockRepository.isSoldOut(dealId)) {
            throw new BusinessException(TimeDealErrorCode.TIMEDEAL_SOLD_OUT);
        }
        return deal.discountOf(target.getPrice());
    }

    // [5] 결제 승인 직전 선착순 차감 (Lua 한 번)
    public void claim(Long dealId, Long userId, Long orderId) {
        // 같은 주문 재시도(승인 응답이 안 와서 다시 누름)면 이미 잡아 둔 몫 → 통과
        if (stockRepository.isOwner(dealId, userId, orderId)) {
            return;
        }
        TimeDealEntity deal = findDeal(dealId);
        if (!deal.isOpen(LocalDateTime.now(SEOUL))) {
            throw new BusinessException(TimeDealErrorCode.TIMEDEAL_NOT_OPEN);
        }
        long result = stockRepository.tryClaim(dealId, userId, orderId);
        if (result == TimeDealStockRedisRepository.SOLD_OUT) {
            throw new BusinessException(TimeDealErrorCode.TIMEDEAL_SOLD_OUT);
        }
        if (result == TimeDealStockRedisRepository.ALREADY_BOUGHT) {
            throw new BusinessException(TimeDealErrorCode.TIMEDEAL_ALREADY_BOUGHT);
        }
        if (result == TimeDealStockRedisRepository.NOT_READY) {
            throw new BusinessException(TimeDealErrorCode.TIMEDEAL_NOT_READY);
        }
    }

    // [6] 승인 실패 → 이 주문으로 잡은 몫만 되돌림
    public void rollback(Long dealId, Long userId, Long orderId) {
        stockRepository.rollback(dealId, userId, orderId);
    }

    // [6-1] 접수 전 고객 취소 → 이 주문으로 잡은 몫을 되돌림 (DUDU-113 후속)
    // 취소·환불은 이미 끝났으므로 Redis 오류가 나도 취소 응답은 그대로 보내고 로그만 남김
    public void releaseOnCancel(Long dealId, Long userId, Long orderId) {
        if (dealId == null) {
            return;     // 타임딜 주문이 아님
        }
        try {
            stockRepository.rollback(dealId, userId, orderId);  // 이 주문 번호로 잡은 몫일 때만 되돌림 (두 번 불려도 한 번만)
        } catch (RuntimeException e) {
            log.warn("타임딜 취소 되돌림 실패 dealId={} orderId={}", dealId, orderId, e);
        }
    }

    // [7] 가게 거절 → 타임딜 주문이면 가게별 거절 횟수 +1 (보상·수량 복구 없음)
    @Transactional(readOnly = true)
    public void recordReject(Long orderId) {
        OrderEntity order = orderRepository.findById(orderId).orElse(null);
        if (order == null || order.getTimeDealId() == null) {
            return;
        }
        stockRepository.addReject(order.getTimeDealId(), order.getStore().getId());
    }

    private TimeDealEntity findDeal(Long dealId) {
        return timeDealRepository.findById(dealId)
                .orElseThrow(() -> new BusinessException(TimeDealErrorCode.TIMEDEAL_NOT_FOUND));
    }

    private void checkCreate(TimeDealCreateRequest req) {
        if (req == null || isBlank(req.getBrandKeyword()) || isBlank(req.getMenuKeyword())
                || req.getStartsAt() == null || req.getEndsAt() == null
                || !req.getStartsAt().isBefore(req.getEndsAt())
                || req.getTotalQuantity() <= 0
                || req.getDiscountPercent() < 1 || req.getDiscountPercent() > 100) {
            throw new BusinessException(TimeDealErrorCode.TIMEDEAL_INVALID);
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}