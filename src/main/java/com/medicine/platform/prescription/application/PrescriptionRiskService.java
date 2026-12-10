package com.medicine.platform.prescription.application;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.medicine.platform.prescription.domain.DrugSafety;
import com.medicine.platform.prescription.domain.Prescription;
import com.medicine.platform.prescription.domain.PrescriptionItem;
import com.medicine.platform.prescription.domain.PrescriptionRisk;
import com.medicine.platform.prescription.domain.PrescriptionRiskChecker;

/**
 * 机器预审：把处方的药品安全属性装配好，交给纯函数规则集判断。
 *
 * <p>只读、无事务、不写库；审方页与「审核通过」共用同一套规则，避免前端提示与后端拦截不一致。</p>
 */
@Service
public class PrescriptionRiskService {

    private final DrugSafetyPort drugSafetyPort;

    public PrescriptionRiskService(DrugSafetyPort drugSafetyPort) {
        this.drugSafetyPort = drugSafetyPort;
    }

    public List<PrescriptionRisk> analyze(Prescription prescription) {
        if (prescription == null || prescription.getItems() == null || prescription.getItems().isEmpty()) {
            return List.of();
        }
        Map<Long, DrugSafety> drugs = new HashMap<>();
        for (PrescriptionItem item : prescription.getItems()) {
            Long drugId = item.getDrugId();
            if (drugId != null && !drugs.containsKey(drugId)) {
                drugs.put(drugId, drugSafetyPort.find(drugId).orElse(null));
            }
        }
        return PrescriptionRiskChecker.check(prescription.getItems(), drugs);
    }

    public boolean hasRedRisk(List<PrescriptionRisk> risks) {
        return PrescriptionRiskChecker.hasRed(risks);
    }
}
