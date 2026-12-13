package com.main2.delivery.customer.service.deliveryfee;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.main2.delivery.core.entity.OrderStatus;
import com.main2.delivery.core.entity.RobotStatus;
import com.main2.delivery.core.entity.StoreEntity;
import com.main2.delivery.customer.repository.delivery.GeoPoint;
import com.main2.delivery.customer.repository.delivery.RobotRepository;
import com.main2.delivery.customer.repository.order.OrderRepository;
import com.main2.delivery.customer.util.DistanceUtils;

// 가게 반경 안의 수요(로봇을 기다리는 주문)·공급(대기 로봇)을 센다 (DUDU-62)
// DB에서는 위경도 사각형으로 후보를 좁히고, 정확한 거리는 하버사인으로 한 번 더 거름
@Component
public class DeliveryDemandReader {

    // 로봇이 아직 안 붙었거나 곧 필요한 주문 상태 (결제대기는 아직 주문이 아님)
    private static final List<OrderStatus> WAITING_ROBOT = List.of(
            OrderStatus.PENDING, OrderStatus.ACCEPTED, OrderStatus.COOKING, OrderStatus.COOKED);
    private static final double METERS_PER_LAT_DEGREE = 111_320;

    private final OrderRepository orderRepository;
    private final RobotRepository robotRepository;
    private final int radiusM;

    public DeliveryDemandReader(OrderRepository orderRepository, RobotRepository robotRepository,
                                @Value("${ddip.delivery-fee.radius-m:3000}") int radiusM) {
        this.orderRepository = orderRepository;
        this.robotRepository = robotRepository;
        this.radiusM = radiusM;
    }

    // 가게 한 곳 (장바구니·주문·가게 상세)
    @Transactional(readOnly = true)
    public DeliveryDemand read(BigDecimal lat, BigDecimal lng) {
        Box box = boxAround(lat.doubleValue(), lat.doubleValue(), lng.doubleValue(), lng.doubleValue());
        List<GeoPoint> orders = findOrders(box);
        List<GeoPoint> robots = findRobots(box);
        return new DeliveryDemand(countWithin(orders, lat, lng), countWithin(robots, lat, lng));
    }

    // 가게 여러 곳 (가게 목록·찜 목록): 전체를 감싸는 사각형으로 주문·로봇을 한 번씩만 조회
    @Transactional(readOnly = true)
    public Map<Long, DeliveryDemand> readAll(List<StoreEntity> stores) {
        Map<Long, DeliveryDemand> result = new HashMap<>();
        if (stores.isEmpty()) {
            return result;
        }
        double minLat = Double.MAX_VALUE, maxLat = -Double.MAX_VALUE;
        double minLng = Double.MAX_VALUE, maxLng = -Double.MAX_VALUE;
        for (StoreEntity store : stores) {
            minLat = Math.min(minLat, store.getLat().doubleValue());
            maxLat = Math.max(maxLat, store.getLat().doubleValue());
            minLng = Math.min(minLng, store.getLng().doubleValue());
            maxLng = Math.max(maxLng, store.getLng().doubleValue());
        }
        Box box = boxAround(minLat, maxLat, minLng, maxLng);
        List<GeoPoint> orders = findOrders(box);
        List<GeoPoint> robots = findRobots(box);
        for (StoreEntity store : stores) {
            result.put(store.getId(), new DeliveryDemand(
                    countWithin(orders, store.getLat(), store.getLng()),
                    countWithin(robots, store.getLat(), store.getLng())));
        }
        return result;
    }

    private List<GeoPoint> findOrders(Box box) {
        return orderRepository.findStorePointsWaitingRobot(
                WAITING_ROBOT, box.minLat(), box.maxLat(), box.minLng(), box.maxLng());
    }

    private List<GeoPoint> findRobots(Box box) {
        return robotRepository.findPointsInBox(
                RobotStatus.IDLE, box.minLat(), box.maxLat(), box.minLng(), box.maxLng());
    }

    // 범위를 반경만큼 넓힌 사각형 (경도 1도의 길이는 위도가 높을수록 짧아져서 더 넓은 쪽 기준)
    private Box boxAround(double minLat, double maxLat, double minLng, double maxLng) {
        double latDelta = radiusM / METERS_PER_LAT_DEGREE;
        double widestLat = Math.max(Math.abs(minLat), Math.abs(maxLat));
        double lngDelta = radiusM / (METERS_PER_LAT_DEGREE * Math.cos(Math.toRadians(widestLat)));
        return new Box(scale(minLat - latDelta), scale(maxLat + latDelta),
                       scale(minLng - lngDelta), scale(maxLng + lngDelta));
    }

    // 사각형 모서리는 반경보다 멀어서 실제 거리로 한 번 더 거름
    private int countWithin(List<GeoPoint> points, BigDecimal lat, BigDecimal lng) {
        return (int) points.stream()
                .filter(p -> DistanceUtils.meters(lat, lng, p.getLat(), p.getLng()) <= radiusM)
                .count();
    }

    private BigDecimal scale(double value) {
        return BigDecimal.valueOf(value).setScale(7, RoundingMode.HALF_UP);
    }

    private record Box(BigDecimal minLat, BigDecimal maxLat, BigDecimal minLng, BigDecimal maxLng) {
    }
}