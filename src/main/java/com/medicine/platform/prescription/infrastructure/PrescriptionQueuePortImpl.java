package com.medicine.platform.prescription.infrastructure;

import java.util.List;

import org.springframework.stereotype.Repository;

import com.medicine.platform.common.api.PageQuery;
import com.medicine.platform.common.api.PageResponse;
import com.medicine.platform.prescription.application.PrescriptionQueuePort;
import com.medicine.platform.prescription.domain.Prescription;
import com.medicine.platform.prescription.domain.PrescriptionItem;
import com.medicine.platform.prescription.domain.PrescriptionStatus;

/**
 * 药师审方队列查询端口实现：委托 MyBatis Mapper 读取主表与明细，组装为聚合。
 */
@Repository
public class PrescriptionQueuePortImpl implements PrescriptionQueuePort {

    private final PrescriptionMapper prescriptionMapper;

    public PrescriptionQueuePortImpl(PrescriptionMapper prescriptionMapper) {
        this.prescriptionMapper = prescriptionMapper;
    }

    @Override
    public PageResponse<Prescription> listQueue(PrescriptionStatus status, int page, int size) {
        PageQuery paging = PageQuery.of(page, size);
        long total = prescriptionMapper.countByStatus(status);
        List<Prescription> items = prescriptionMapper.findByStatus(status, paging.size(),
                        (int) paging.offset()).stream()
                .map(this::assemble)
                .toList();
        return PageResponse.of(items, paging.page(), paging.size(), paging.total(total));
    }

    private Prescription assemble(Prescription row) {
        List<PrescriptionItem> items = prescriptionMapper.findItemsByPrescriptionId(row.getId());
        Prescription prescription = Prescription.reconstitute(row.getId(), row.getPrescriptionNo(),
                row.getOrderId(), row.getDoctorId(), row.getPatientId(), row.getDiagnosis(),
                row.getStatus(), row.getRejectReason(), row.getCancelReason(), row.getSubmittedAt(),
                row.getValidUntil(), row.getDispensedAt(), row.getVersion(), row.getCreatedAt(),
                row.getUpdatedAt(), items);
        prescription.attachDisplayNames(row.getPatientName(), row.getDoctorName());
        return prescription;
    }
}
