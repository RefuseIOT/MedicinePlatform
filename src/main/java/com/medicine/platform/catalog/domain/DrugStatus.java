package com.medicine.platform.catalog.domain;

/**
 * 药品状态。停用后不能开入新处方，历史处方以快照为准。
 */
public enum DrugStatus {

    ENABLED("启用"),
    DISABLED("停用");

    private final String label;

    DrugStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
