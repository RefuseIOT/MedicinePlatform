package com.medicine.platform.prescription.infrastructure;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Repository;

import com.medicine.platform.prescription.domain.Prescription;
import com.medicine.platform.prescription.domain.PrescriptionItem;
import com.medicine.platform.prescription.domain.PrescriptionRepository;
import com.medicine.platform.prescription.domain.PrescriptionStatus;

/**
 * 处方仓储实现：委托 MyBatis Mapper 读取主表与明细，组装为聚合后返回。
 */
@Repository
public class PrescriptionRepositoryImpl implements PrescriptionRepository {

    private final PrescriptionMapper prescriptionMapper;

    public PrescriptionRepositoryImpl(PrescriptionMapper prescriptionMapper) {
        this.prescriptionMapper = prescriptionMapper;
    }

    @Override
    public Optional<Prescription> findAggregateById(Long id) {
        return Optional.ofNullable(prescriptionMapper.findById(id)).map(this::assemble);
    }

    @Override
    public Optional<Prescription> findAggregateByIdAndDoctorId(Long id, Long doctorId) {
        return Optional.ofNullable(prescriptionMapper.findByIdAndDoctorId(id, doctorId))
                .map(this::assemble);
    }

    @Override
    public Optional<Prescription> findAggregateByIdAndPatientId(Long id, Long patientId) {
        return Optional.ofNullable(prescriptionMapper.findByIdAndPatientId(id, patientId))
                .map(this::assemble);
    }

    @Override
    public Optional<Prescription> findAggregateByOrderIdAndPatientId(Long orderId, Long patientId) {
        return Optional.ofNullable(prescriptionMapper.findByOrderIdAndPatientId(orderId, patientId))
                .map(this::assemble);
    }

    @Override
    public Optional<Prescription> findAggregateByOrderIdAndDoctorId(Long orderId, Long doctorId) {
        return Optional.ofNullable(prescriptionMapper.findByOrderIdAndDoctorId(orderId, doctorId))
                .map(this::assemble);
    }

    @Override
    public Long insert(Prescription prescription) {
        prescriptionMapper.insert(prescription);
        for (PrescriptionItem item : prescription.getItems()) {
            prescriptionMapper.insertItem(prescription.getId(), item);
        }
        return prescription.getId();
    }

    @Override
    public boolean updateWithVersion(Prescription prescription, PrescriptionStatus expectedStatus,
                                     int expectedVersion) {
        if (prescriptionMapper.updateWithVersion(prescription, expectedStatus, expectedVersion) == 0) {
            return false;
        }
        prescriptionMapper.deleteItemsByPrescriptionId(prescription.getId());
        for (PrescriptionItem item : prescription.getItems()) {
            prescriptionMapper.insertItem(prescription.getId(), item);
        }
        return true;
    }

    @Override
    public List<Prescription> findByStatus(PrescriptionStatus status, int limit, int offset) {
        return prescriptionMapper.findByStatus(status, limit, offset).stream()
                .map(this::assemble)
                .toList();
    }

    @Override
    public List<Prescription> findByDoctorId(Long doctorId, PrescriptionStatus status,
                                             String patientName, Long orderId, int limit, int offset) {
        return prescriptionMapper.findByDoctorId(doctorId, status, patientName, orderId, limit, offset)
                .stream()
                .map(this::assemble)
                .toList();
    }

    @Override
    public long countByDoctorId(Long doctorId, PrescriptionStatus status, String patientName,
                                Long orderId) {
        return prescriptionMapper.countByDoctorId(doctorId, status, patientName, orderId);
    }

    @Override
    public List<Prescription> findExpired(LocalDateTime before, int limit) {
        return prescriptionMapper.findExpired(before, limit).stream()
                .map(this::assemble)
                .toList();
    }

    private Prescription assemble(Prescription row) {
        List<PrescriptionItem> items = prescriptionMapper.findItemsByPrescriptionId(row.getId());
        Prescription prescription = Prescription.reconstitute(row.getId(), row.getPrescriptionNo(),
                row.getOrderId(), row.getDoctorId(), row.getPatientId(), row.getDiagnosis(),
                row.getStatus(), row.getRejectReason(), row.getCancelReason(), row.getSubmittedAt(),
                row.getValidUntil(), row.getDispensedAt(), row.getVersion(), row.getCreatedAt(),
                row.getUpdatedAt(), items);
        prescription.attachDisplayNames(row.getPatientName(), row.getDoctorName());
        prescription.attachPatientPhoneSuffix(row.getPatientPhoneSuffix());
        return prescription;
    }
}
