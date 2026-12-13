package com.main2.delivery.store.service.supplier;

import java.util.List;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.store.dto.supplier.IngredientSupplierResponse;
import com.main2.delivery.store.dto.supplier.SupplierDetailResponse;
import com.main2.delivery.store.dto.supplier.SupplierRequest;
import com.main2.delivery.store.dto.supplier.SupplierResponse;
import com.main2.delivery.store.exception.StoreErrorCode;
import com.main2.delivery.store.repository.IngredientSupplierRepository;
import com.main2.delivery.store.repository.SupplierRepository;
import com.main2.delivery.store.repository.SupplierRow;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class SupplierService {
    private final SupplierRepository supplierRepository;
    private final IngredientSupplierRepository ingredientSupplierRepository;

    public SupplierResponse create(SupplierRequest req){
        Long id;
        try{
            id = supplierRepository.save(req.name().strip(), blankToNull(req.phone()),
                    blankToNull(req.managerName()), blankToNull(req.memo()));
        } catch (DuplicateKeyException e){
            throw new BusinessException(StoreErrorCode.SUPPLIER_ALREADY_EXISTS);
        }
        return SupplierResponse.from(find(id));
    }

    public List<SupplierResponse> getSuppliers(){
        return supplierRepository.findAll().stream().map(SupplierResponse::from).toList();
    }

    // [목적] 거래처 상세 + 이 거래처에서 사는 재료들
    public SupplierDetailResponse getSupplier(Long supplierId){
        SupplierRow supplier = find(supplierId);
        List<IngredientSupplierResponse> items = ingredientSupplierRepository.findBySupplier(supplierId).stream()
                .map(IngredientSupplierResponse::from)
                .toList();
        return new SupplierDetailResponse(SupplierResponse.from(supplier), items);
    }

    public SupplierResponse update(Long supplierId, SupplierRequest req){
        int updated;
        try{
            updated = supplierRepository.update(supplierId, req.name().strip(), blankToNull(req.phone()),
                    blankToNull(req.managerName()), blankToNull(req.memo()));
        } catch (DuplicateKeyException e){
            throw new BusinessException(StoreErrorCode.SUPPLIER_ALREADY_EXISTS);
        }
        if (updated == 0){
            throw new BusinessException(StoreErrorCode.SUPPLIER_NOT_FOUND);
        }
        return SupplierResponse.from(find(supplierId));
    }

    // [목적] 삭제 표시 + 이 거래처의 재료 연결 삭제 (한 트랜잭션)
    //        거래처 행을 먼저 바꿔 잠가 두므로, 동시에 들어온 연결 추가는 기다린 뒤 "삭제됨"을 보고 404
    @Transactional
    public void delete(Long supplierId){
        if (supplierRepository.softDelete(supplierId) == 0){
            throw new BusinessException(StoreErrorCode.SUPPLIER_NOT_FOUND);
        }
        ingredientSupplierRepository.deleteBySupplier(supplierId);
    }

    private SupplierRow find(Long supplierId){
        return supplierRepository.findById(supplierId)
                .orElseThrow(() -> new BusinessException(StoreErrorCode.SUPPLIER_NOT_FOUND));
    }

    // [목적] 선택 칸은 빈 글자("", "  ")를 NULL 로 저장
    private static String blankToNull(String value){
        return value == null || value.isBlank() ? null : value.strip();
    }
}
