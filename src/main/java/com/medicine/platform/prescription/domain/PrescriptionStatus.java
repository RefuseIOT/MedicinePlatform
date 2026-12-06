package com.medicine.platform.prescription.domain;

/**
 * 处方状态。与需求附录 A.1 一致：6 个状态、9 条迁移。
 *
 * <p>命名采用「等待某个动作」的范式：PENDING_REVIEW = 待审核，
 * PENDING_DISPENSING = 待核销（需求中亦称「已流转」）。</p>
 */
public enum PrescriptionStatus {

    DRAFT("待提交", true),
    PENDING_REVIEW("待审核", false),
    REJECTED("已驳回", true),
    PENDING_DISPENSING("待核销", false),
    DISPENSED("已核销", false),
    CANCELLED("已作废", false);

    private final String label;
    private final boolean editable;

    PrescriptionStatus(String label, boolean editable) {
        this.label = label;
        this.editable = editable;
    }

    public String getLabel() {
        return label;
    }

    /**
     * 是否允许医生编辑诊断与明细：只有待提交、已驳回可编辑。
     */
    public boolean isEditable() {
        return editable;
    }

    /**
     * 是否为终态：已核销、已作废。
     */
    public boolean isTerminal() {
        return this == DISPENSED || this == CANCELLED;
    }
}
