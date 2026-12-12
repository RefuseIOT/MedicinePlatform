package com.medicine.platform.prescription.application;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.medicine.platform.common.audit.AuditPort;
import com.medicine.platform.common.audit.OperationLog;
import com.medicine.platform.common.audit.OperationResult;
import com.medicine.platform.common.exception.BizException;
import com.medicine.platform.prescription.domain.Prescription;
import com.medicine.platform.prescription.domain.PrescriptionFlowRecord;
import com.medicine.platform.prescription.domain.PrescriptionFlowRecordRepository;
import com.medicine.platform.prescription.domain.PrescriptionRepository;
import com.medicine.platform.prescription.domain.PrescriptionStatus;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 处方过期任务（T9）：扫描待核销且超过有效期的处方，置为已作废并写流转/审计。
 *
 * <p>每批最多 100 条，条件更新使用 status + version；单条状态被并发修改时跳过，
 * 不阻塞整批。</p>
 */
@Component
public class PrescriptionExpiryTask {

    private static final Logger log = LoggerFactory.getLogger(PrescriptionExpiryTask.class);

    static final int BATCH_SIZE = 100;

    private final PrescriptionRepository prescriptionRepository;
    private final PrescriptionFlowRecordRepository flowRecordRepository;
    private final AuditPort auditPort;

    public PrescriptionExpiryTask(PrescriptionRepository prescriptionRepository,
                                  PrescriptionFlowRecordRepository flowRecordRepository,
                                  AuditPort auditPort) {
        this.prescriptionRepository = prescriptionRepository;
        this.flowRecordRepository = flowRecordRepository;
        this.auditPort = auditPort;
    }

    @Scheduled(
            fixedDelayString = "${prescription.expiry.interval-ms:3600000}",
            initialDelayString = "${prescription.expiry.initial-delay-ms:60000}")
    @Transactional
    public void expireOverduePrescriptions() {
        expireOverdue(LocalDateTime.now());
    }

    /**
     * 抽取为包内方法，便于固定时钟测试。
     */
    int expireOverdue(LocalDateTime now) {
        List<Prescription> candidates = prescriptionRepository.findExpired(now, BATCH_SIZE);
        int expired = 0;
        for (Prescription prescription : candidates) {
            int version = prescription.getVersion();
            try {
                PrescriptionFlowRecord record = prescription.expire(version, now);
                if (!prescriptionRepository.updateWithVersion(prescription,
                        PrescriptionStatus.PENDING_DISPENSING, version)) {
                    log.debug("处方 {} 已被并发修改，跳过过期作废", prescription.getId());
                    continue;
                }
                flowRecordRepository.append(record);
                recordExpireAudit(prescription);
                expired++;
            } catch (BizException ex) {
                log.debug("跳过处方 {}：{}", prescription.getId(), ex.getMessage());
            }
        }
        if (expired > 0) {
            log.info("处方过期任务：作废 {} 张待核销处方", expired);
        }
        return expired;
    }

    private void recordExpireAudit(Prescription prescription) {
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("from", PrescriptionStatus.PENDING_DISPENSING.name());
        detail.put("to", PrescriptionStatus.CANCELLED.name());
        detail.put("reason", "EXPIRED");
        auditPort.record(new OperationLog(null, null, null, "SYSTEM",
                "PRESCRIPTION_EXPIRE", "PRESCRIPTION", prescription.getId(),
                OperationResult.SUCCESS, null, null, detail, LocalDateTime.now()));
    }
}
