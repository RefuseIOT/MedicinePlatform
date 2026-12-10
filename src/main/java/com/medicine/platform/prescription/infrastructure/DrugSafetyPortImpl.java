package com.medicine.platform.prescription.infrastructure;

import java.util.Optional;

import org.springframework.stereotype.Repository;

import com.medicine.platform.prescription.application.DrugSafetyPort;
import com.medicine.platform.prescription.domain.DrugSafety;

/**
 * 药品安全属性端口实现：查一次 drug 表，转成领域读模型。
 */
@Repository
public class DrugSafetyPortImpl implements DrugSafetyPort {

    private final DrugSafetyMapper drugSafetyMapper;

    public DrugSafetyPortImpl(DrugSafetyMapper drugSafetyMapper) {
        this.drugSafetyMapper = drugSafetyMapper;
    }

    @Override
    public Optional<DrugSafety> find(Long drugId) {
        if (drugId == null) {
            return Optional.empty();
        }
        DrugSafetyRow row = drugSafetyMapper.findById(drugId);
        if (row == null) {
            return Optional.empty();
        }
        return Optional.of(new DrugSafety(row.getId(), row.getName(), row.getStrength(),
                row.getDoseUnit(), row.getMaxDailyDose(), row.getMaxDays(), row.getAllergen(),
                row.getAntibioticLevel()));
    }
}
