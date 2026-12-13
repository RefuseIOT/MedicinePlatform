package com.medicine.platform.consultation.application;

import java.math.BigDecimal;

public record RefundSummary(long pending, long refunded, long none, BigDecimal pendingAmount) {
}
