package com.medicine.platform.prescription.infrastructure;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import com.medicine.platform.consultation.application.PrescriptionCompletionStatus;
import com.medicine.platform.consultation.application.PrescriptionCompletionStatus.PrescriptionSummary;
import com.medicine.platform.consultation.application.PrescriptionLookupPort;

import org.springframework.stereotype.Repository;

@Repository
public class PrescriptionLookupPortImpl implements PrescriptionLookupPort {

    private final PrescriptionLookupMapper mapper;

    public PrescriptionLookupPortImpl(PrescriptionLookupMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public PrescriptionCompletionStatus getCompletionStatus(Long orderId, LocalDateTime now) {
        PrescriptionSummary usable = null;
        List<PrescriptionSummary> blockers = new ArrayList<>();
        for (PrescriptionSummary summary : mapper.findForCompletion(orderId, now)) {
            switch (summary.status()) {
                case "DRAFT", "PENDING_REVIEW", "REJECTED" -> blockers.add(summary);
                case "DISPENSED", "PENDING_DISPENSING" -> {
                    if (usable == null) {
                        usable = summary;
                    }
                }
                default -> throw new IllegalStateException("Unexpected prescription status: " + summary.status());
            }
        }
        return new PrescriptionCompletionStatus(usable, List.copyOf(blockers));
    }
}
