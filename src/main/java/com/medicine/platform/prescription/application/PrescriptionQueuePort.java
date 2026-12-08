package com.medicine.platform.prescription.application;

import com.medicine.platform.common.api.PageResponse;
import com.medicine.platform.prescription.domain.Prescription;
import com.medicine.platform.prescription.domain.PrescriptionStatus;

/**
 * 药师审方队列查询端口（读模型），由 infrastructure 层实现。
 */
public interface PrescriptionQueuePort {

    /**
     * 按状态分页查询处方队列，按提交时间升序（先提交先审）。
     */
    PageResponse<Prescription> listQueue(PrescriptionStatus status, int page, int size);
}
