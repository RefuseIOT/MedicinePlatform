package com.medicine.platform.catalog.application;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.medicine.platform.catalog.domain.Drug;
import com.medicine.platform.catalog.domain.DrugRepository;
import com.medicine.platform.catalog.domain.DrugStatus;
import com.medicine.platform.common.api.ErrorCode;
import com.medicine.platform.common.exception.BizException;
import com.medicine.platform.common.security.CurrentUser;
import com.medicine.platform.common.security.Role;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 药品目录应用服务：编排药品的新增、修改、启停与调价，状态与版本由领域聚合维护。
 */
@Service
public class DrugAppService {

    private final DrugRepository drugRepository;
    private final DrugQueryPort drugQueryPort;

    public DrugAppService(DrugRepository drugRepository, DrugQueryPort drugQueryPort) {
        this.drugRepository = drugRepository;
        this.drugQueryPort = drugQueryPort;
    }

    /**
     * 新增药品：药师/管理员操作，编码唯一。
     */
    @Transactional
    public Drug createDrug(CurrentUser currentUser, String code, String name, String specification,
                           BigDecimal unitPrice, boolean prescriptionRequired) {
        assertMaintainer(currentUser);
        String finalCode = (code == null || code.isBlank()) ? generateCode() : code.trim();
        if (drugQueryPort.findByCode(finalCode).isPresent()) {
            throw new BizException(ErrorCode.DUPLICATE_DRUG_CODE);
        }
        Drug drug = Drug.create(finalCode, name, specification, unitPrice, prescriptionRequired,
                LocalDateTime.now());
        drugRepository.insert(drug);
        return drug;
    }

    /**
     * 未传编码时自动生成 DRUG001、DRUG002……；跳过已被占用的编码。
     * 前端不再要求管理员手填编码，避免手滑重复或漏填。
     */
    private String generateCode() {
        for (int number = 1; number <= 9999; number++) {
            String candidate = String.format("DRUG%03d", number);
            if (drugQueryPort.findByCode(candidate).isEmpty()) {
                return candidate;
            }
        }
        throw new BizException(ErrorCode.CONFLICT.getCode(), "药品编码已用尽，请联系管理员处理");
    }

    /**
     * 修改药品目录信息（名称/规格/处方药标记）。
     */
    @Transactional
    public Drug updateCatalog(CurrentUser currentUser, Long id, String name, String specification,
                              boolean prescriptionRequired, int version) {
        assertMaintainer(currentUser);
        Drug drug = findDrug(id);
        drug.updateCatalog(name, specification, prescriptionRequired, version, LocalDateTime.now());
        updateOrConflict(drug, version);
        return drug;
    }

    /**
     * 启停药品。
     */
    @Transactional
    public Drug changeStatus(CurrentUser currentUser, Long id, DrugStatus status, int version) {
        assertMaintainer(currentUser);
        Drug drug = findDrug(id);
        drug.changeStatus(status, version, LocalDateTime.now());
        updateOrConflict(drug, version);
        return drug;
    }

    /**
     * 调整药品单价。
     */
    @Transactional
    public Drug changePrice(CurrentUser currentUser, Long id, BigDecimal unitPrice, int version) {
        assertMaintainer(currentUser);
        Drug drug = findDrug(id);
        drug.changePrice(unitPrice, version, LocalDateTime.now());
        updateOrConflict(drug, version);
        return drug;
    }

    private Drug findDrug(Long id) {
        return drugRepository.findById(id)
                .orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND));
    }

    private void updateOrConflict(Drug drug, int expectedVersion) {
        if (!drugRepository.updateWithVersion(drug, expectedVersion)) {
            throw new BizException(ErrorCode.VERSION_CONFLICT);
        }
    }

    private void assertMaintainer(CurrentUser user) {
        if (user.role() != Role.PHARMACIST && user.role() != Role.ADMIN) {
            throw new BizException(ErrorCode.FORBIDDEN.getCode(), "仅药师或管理员可维护药品目录");
        }
    }
}
