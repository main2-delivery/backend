package com.main2.delivery.owner.dto.order;

import com.main2.delivery.core.entity.OrderEntity;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.domain.Page;

import java.util.List;

// 주문 내역 한 페이지 (고객 서버 OrderListResponse 와 같은 모양)
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OwnerOrderHistoryResponseDto {
    private List<OwnerOrderHistoryItemDto> orders;
    private int page;
    private int size;
    private long totalElements;
    private boolean hasNext;

    public static OwnerOrderHistoryResponseDto from(Page<OrderEntity> result, List<OwnerOrderHistoryItemDto> orders) {
        return OwnerOrderHistoryResponseDto.builder()
                .orders(orders)
                .page(result.getNumber())
                .size(result.getSize())
                .totalElements(result.getTotalElements())
                .hasNext(result.hasNext())
                .build();
    }
}
