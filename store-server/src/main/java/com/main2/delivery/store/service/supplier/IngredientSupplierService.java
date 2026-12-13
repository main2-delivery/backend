package com.main2.delivery.store.service.supplier;

import java.util.List;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.store.dto.supplier.IngredientSupplierCreateRequest;
import com.main2.delivery.store.dto.supplier.IngredientSupplierResponse;
import com.main2.delivery.store.dto.supplier.IngredientSupplierUpdateRequest;
import com.main2.delivery.store.exception.StoreErrorCode;
import com.main2.delivery.store.repository.IngredientRepository;
import com.main2.delivery.store.repository.IngredientSupplierRepository;
import com.main2.delivery.store.repository.IngredientSupplierRow;
import com.main2.delivery.store.repository.SupplierRepository;

import lombok.RequiredArgsConstructor;

// [목적] 재료-거래처 연결. "재료당 기본 거래처 하나"를 지키려고,
//        연결을 바꾸는 작업은 모두 먼저 재료 행을 잠가서(FOR UPDATE) 같은 재료의 작업을 한 줄로 세운다
@Service
@RequiredArgsConstructor
public class IngredientSupplierService {
    private final IngredientRepository ingredientRepository;
    private final SupplierRepository supplierRepository;
    private final IngredientSupplierRepository ingredientSupplierRepository;

    public List<IngredientSupplierResponse> getByIngredient(Long ingredientId){
        if (ingredientRepository.findById(ingredientId, List.of()).isEmpty()){
            throw new BusinessException(StoreErrorCode.INGREDIENT_NOT_FOUND);
        }
        return ingredientSupplierRepository.findByIngredient(ingredientId).stream()
                .map(IngredientSupplierResponse::from)
                .toList();
    }

    // [목적] 연결 추가. 이 재료의 첫 연결이면 자동으로 기본 거래처
    @Transactional
    public IngredientSupplierResponse create(Long ingredientId, IngredientSupplierCreateRequest req){
        lockIngredient(ingredientId);
        if (!supplierRepository.existsForShare(req.supplierId())){
            throw new BusinessException(StoreErrorCode.SUPPLIER_NOT_FOUND);
        }

        boolean first = ingredientSupplierRepository.countByIngredient(ingredientId) == 0;
        Long id;
        try{
            id = ingredientSupplierRepository.save(ingredientId, req.supplierId(), req.packName().strip(),
                    req.packQty(), req.packPrice(), first);
        } catch (DuplicateKeyException e){
            throw new BusinessException(StoreErrorCode.INGREDIENT_SUPPLIER_ALREADY_EXISTS);
        }
        return IngredientSupplierResponse.from(find(id));
    }

    public IngredientSupplierResponse update(Long ingredientSupplierId, IngredientSupplierUpdateRequest req){
        if (ingredientSupplierRepository.update(ingredientSupplierId, req.packName().strip(), req.packQty(), req.packPrice()) == 0){
            throw new BusinessException(StoreErrorCode.INGREDIENT_SUPPLIER_NOT_FOUND);
        }
        return IngredientSupplierResponse.from(find(ingredientSupplierId));
    }

    // [목적] 기본 거래처 지정: 기존 기본 해제 → 이 연결을 기본으로 (한 트랜잭션)
    @Transactional
    public IngredientSupplierResponse setDefault(Long ingredientSupplierId){
        IngredientSupplierRow link = find(ingredientSupplierId);
        lockIngredient(link.ingredientId());

        ingredientSupplierRepository.clearDefault(link.ingredientId());
        ingredientSupplierRepository.markDefault(ingredientSupplierId);
        return IngredientSupplierResponse.from(find(ingredientSupplierId));
    }

    // [목적] 연결 삭제. 기본이었다면 그 재료는 기본 거래처가 없는 상태가 됨
    @Transactional
    public void delete(Long ingredientSupplierId){
        IngredientSupplierRow link = find(ingredientSupplierId);
        lockIngredient(link.ingredientId());

        if (ingredientSupplierRepository.delete(ingredientSupplierId) == 0){
            throw new BusinessException(StoreErrorCode.INGREDIENT_SUPPLIER_NOT_FOUND);
        }
    }

    // [목적] 재료 행 잠금 + 사용 중인 재료인지 확인 (삭제된 재료면 404)
    private void lockIngredient(Long ingredientId){
        if (ingredientRepository.findStockForUpdate(ingredientId).isEmpty()){
            throw new BusinessException(StoreErrorCode.INGREDIENT_NOT_FOUND);
        }
    }

    private IngredientSupplierRow find(Long ingredientSupplierId){
        return ingredientSupplierRepository.findById(ingredientSupplierId)
                .orElseThrow(() -> new BusinessException(StoreErrorCode.INGREDIENT_SUPPLIER_NOT_FOUND));
    }
}
