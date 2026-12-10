package com.medicine.platform.prescription.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;

import com.medicine.platform.common.audit.AuditPort;
import com.medicine.platform.prescription.domain.Prescription;
import com.medicine.platform.prescription.domain.PrescriptionFlowRecordRepository;
import com.medicine.platform.prescription.domain.PrescriptionRepository;
import com.medicine.platform.prescription.domain.PrescriptionStatus;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PrescriptionExpiryTaskTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 11, 10, 0);

    @Mock
    private PrescriptionRepository prescriptionRepository;
    @Mock
    private PrescriptionFlowRecordRepository flowRecordRepository;
    @Mock
    private AuditPort auditPort;

    private PrescriptionExpiryTask task;

    @BeforeEach
    void setUp() {
        task = new PrescriptionExpiryTask(prescriptionRepository, flowRecordRepository, auditPort);
    }

    @Test
    @DisplayName("超期待核销处方作废并写流转/审计")
    void expiresOverduePrescription() {
        Prescription prescription = expired();
        when(prescriptionRepository.findExpired(NOW, 100)).thenReturn(List.of(prescription));
        when(prescriptionRepository.updateWithVersion(prescription,
                PrescriptionStatus.PENDING_DISPENSING, 1)).thenReturn(true);

        int count = task.expireOverdue(NOW);

        assertThat(count).isEqualTo(1);
        assertThat(prescription.getStatus()).isEqualTo(PrescriptionStatus.CANCELLED);
        verify(flowRecordRepository).append(any());
        verify(auditPort).record(any());
    }

    @Test
    @DisplayName("并发修改导致条件更新失败时不重复写流转")
    void skipsWhenVersionChangedConcurrently() {
        Prescription prescription = expired();
        when(prescriptionRepository.findExpired(NOW, 100)).thenReturn(List.of(prescription));
        when(prescriptionRepository.updateWithVersion(prescription,
                PrescriptionStatus.PENDING_DISPENSING, 1)).thenReturn(false);

        assertThat(task.expireOverdue(NOW)).isZero();
        verify(flowRecordRepository, never()).append(any());
        verify(auditPort, never()).record(any());
    }

    private Prescription expired() {
        return Prescription.reconstitute(7L, "RXSEED20261208004", 10L, 2L, 1L,
                "测试过期", PrescriptionStatus.PENDING_DISPENSING, null, null,
                NOW.minusDays(4), NOW.minusDays(1), null, 1, NOW.minusDays(4),
                NOW.minusDays(4), List.of());
    }
}
