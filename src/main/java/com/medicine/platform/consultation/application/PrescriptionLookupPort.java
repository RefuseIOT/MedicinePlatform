package com.medicine.platform.consultation.application;

import java.time.LocalDateTime;

/** 结束问诊所需的处方读模型，由处方模块实现。 */
public interface PrescriptionLookupPort {

    PrescriptionCompletionStatus getCompletionStatus(Long orderId, LocalDateTime now);
}
