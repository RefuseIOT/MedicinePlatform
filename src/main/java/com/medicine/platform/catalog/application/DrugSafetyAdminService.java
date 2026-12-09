package com.medicine.platform.catalog.application;

import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.medicine.platform.catalog.infrastructure.DrugSafetyAdminMapper;
import com.medicine.platform.common.api.ErrorCode;
import com.medicine.platform.common.exception.BizException;
import com.medicine.platform.common.security.CurrentUser;
import com.medicine.platform.common.security.Role;

/**
 * 药品安全参数维护：只有药师与管理员能改（与药品目录维护同一口径）。
 *
 * <p>不配这些字段的药品会被机器预审跳过，所以这里是「可选配置」而非必填。</p>
 */
@Service
public class DrugSafetyAdminService {

    private static final String DEFAULT_LEVEL = "NONE";

    private final DrugSafetyAdminMapper drugSafetyAdminMapper;

    public DrugSafetyAdminService(DrugSafetyAdminMapper drugSafetyAdminMapper) {
        this.drugSafetyAdminMapper = drugSafetyAdminMapper;
    }

    /**
     * 读取安全参数（含 version），供编辑弹窗回填。
     */
    public Map<String, Object> get(CurrentUser currentUser, Long drugId) {
        requireMaintainer(currentUser);
        Map<String, Object> row = drugSafetyAdminMapper.findSafety(drugId);
        if (row == null) {
            throw new BizException(ErrorCode.NOT_FOUND.getCode(), "药品不存在");
        }
        return row;
    }

    /**
     * 更新安全参数。除分级外都允许为空（为空即该药不参与对应规则）。
     *
     * <p>携带 version 做乐观锁：别人先改过时 update 影响 0 行，返回 409/40902，
     * 避免后保存的人静默覆盖前一个人的阈值。</p>
     */
    @Transactional
    public Map<String, Object> update(CurrentUser currentUser, Long drugId, DrugSafetyCommand command) {
        requireMaintainer(currentUser);
        if (drugSafetyAdminMapper.findSafety(drugId) == null) {
            throw new BizException(ErrorCode.NOT_FOUND.getCode(), "药品不存在");
        }
        String level = command.antibioticLevel() == null || command.antibioticLevel().isBlank()
                ? DEFAULT_LEVEL : command.antibioticLevel().trim().toUpperCase();
        if (!level.equals("NONE") && !level.equals("RESTRICTED") && !level.equals("SPECIAL")) {
            throw new BizException(ErrorCode.BAD_REQUEST.getCode(),
                    "抗菌药分级只能是 NONE / RESTRICTED / SPECIAL");
        }
        if (command.strength() != null && command.maxDailyDose() != null
                && command.strength().signum() > 0 && command.maxDailyDose().signum() > 0
                && command.strength().compareTo(command.maxDailyDose()) > 0) {
            throw new BizException(ErrorCode.BAD_REQUEST.getCode(),
                    "单次含量不应大于每日上限，请检查剂量单位是否填反");
        }
        int updated = drugSafetyAdminMapper.updateSafety(drugId, command.version(), command.strength(),
                blankToNull(command.doseUnit()), command.maxDailyDose(), command.maxDays(),
                blankToNull(command.allergen()), level);
        if (updated == 0) {
            throw new BizException(ErrorCode.VERSION_CONFLICT);
        }
        return drugSafetyAdminMapper.findSafety(drugId);
    }

    private void requireMaintainer(CurrentUser currentUser) {
        if (currentUser.role() != Role.PHARMACIST && currentUser.role() != Role.ADMIN) {
            throw new BizException(ErrorCode.FORBIDDEN.getCode(), "仅药师或管理员可维护药品安全参数");
        }
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
