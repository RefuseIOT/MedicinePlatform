package com.medicine.platform.catalog.application;

import com.medicine.platform.catalog.domain.Drug;
import com.medicine.platform.catalog.domain.DrugStatus;
import com.medicine.platform.common.api.ErrorCode;
import com.medicine.platform.common.api.PageResponse;
import com.medicine.platform.common.exception.BizException;
import com.medicine.platform.common.security.CurrentUser;
import com.medicine.platform.common.security.Role;

import org.springframework.stereotype.Service;

/**
 * 药品目录查询应用服务：校验角色后分页查询药品。
 */
@Service
public class DrugQueryService {

    private final DrugQueryPort drugQueryPort;

    public DrugQueryService(DrugQueryPort drugQueryPort) {
        this.drugQueryPort = drugQueryPort;
    }

    /**
     * 分页查询药品：医生、药师、管理员可查，按 id 倒序。
     */
    public PageResponse<Drug> listDrugs(CurrentUser currentUser, String keyword, String status,
                                        int page, int size) {
        assertViewer(currentUser);
        return drugQueryPort.listDrugs(normalizeKeyword(keyword), parseStatus(status), page, size);
    }

    private void assertViewer(CurrentUser user) {
        if (user.role() != Role.DOCTOR && user.role() != Role.PHARMACIST && user.role() != Role.ADMIN) {
            throw new BizException(ErrorCode.FORBIDDEN.getCode(), "无权限查看药品目录");
        }
    }

    private String normalizeKeyword(String keyword) {
        if (keyword == null || keyword.isBlank()) {
            return null;
        }
        return keyword.trim();
    }

    private DrugStatus parseStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        try {
            return DrugStatus.valueOf(status);
        } catch (IllegalArgumentException ex) {
            throw new BizException(ErrorCode.BAD_REQUEST.getCode(), "无效的药品状态");
        }
    }
}
