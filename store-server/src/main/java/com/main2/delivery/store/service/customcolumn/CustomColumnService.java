package com.main2.delivery.store.service.customcolumn;

import java.util.Arrays;
import java.util.List;

import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.store.dto.customcolumn.CustomColumnCreateRequest;
import com.main2.delivery.store.dto.customcolumn.CustomColumnResponse;
import com.main2.delivery.store.dto.customcolumn.CustomUnitResponse;
import com.main2.delivery.store.exception.StoreErrorCode;
import com.main2.delivery.store.repository.CustomColumnRepository;
import com.main2.delivery.store.repository.CustomColumnRow;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j 
@Service 
@RequiredArgsConstructor 
public class CustomColumnService {
    
    private static final int MAX_COLUMNS = 20;

    private final CustomColumnRepository customColumnRepository;

    public List<CustomColumnResponse> getColumns(){
        return customColumnRepository.findAll().stream()
                .map(CustomColumnResponse::from)
                .toList();
    }

    // 화면의 드롭다운용 단위 목록
    public List<CustomUnitResponse> getUnits(){
        return Arrays.stream(CustomUnit.values())
                .map(u -> new CustomUnitResponse(u.name(), u.getLabel()))
                .toList();
    }

    public CustomColumnResponse create(CustomColumnCreateRequest req){
        String label = req.label().strip();

        if (req.unit() != null && req.type() != CustomColumnType.NUMBER){
            throw new BusinessException(StoreErrorCode.CUSTOM_COLUMN_UNIT_NOT_ALLOWED);
        }

        if (customColumnRepository.count() >= MAX_COLUMNS){
            throw new BusinessException(StoreErrorCode.CUSTOM_COLUMN_LIMIT_EXCEEDED);
        }

        Long id;
        try{
            id = customColumnRepository.save(label, req.type(), req.unit());
        } catch (DuplicateKeyException e){
            throw new BusinessException(StoreErrorCode.CUSTOM_COLUMN_ALREADY_EXISTS);
        }

        // id로 실제 컬럼 추가. 실패하면 되돌림
        try{
            customColumnRepository.addColumn(CustomColumnRow.columnName(id), req.type().getSqlType());
        } catch (DataAccessException e) {
            log.error("커스텀 항목 추가 실패 id ={}, 정의를 되돌림", id, e);
            customColumnRepository.deleteById(id);
            throw new BusinessException(StoreErrorCode.CUSTOM_COLUMN_CREATE_FAILED);
        }
        
        return CustomColumnResponse.from(new CustomColumnRow(id, label, req.type(), req.unit()));
    }
}
