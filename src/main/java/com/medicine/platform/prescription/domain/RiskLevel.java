package com.medicine.platform.prescription.domain;

/**
 * 机器预审的风险级别。
 *
 * <p>RED 必须由药师在放行理由里说明后才能通过；AMBER 只提示，不阻断。</p>
 */
public enum RiskLevel {

    RED("高风险"),
    AMBER("提示");

    private final String label;

    RiskLevel(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
