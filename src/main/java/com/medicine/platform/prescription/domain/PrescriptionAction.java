package com.medicine.platform.prescription.domain;

/**
 * 处方状态迁移动作。编号与需求附录 A.3、系统设计规格说明书 §3.4.1 的 T1～T9 一一对应。
 */
public enum PrescriptionAction {

    SUBMIT("提交审核", "T1"),
    WITHDRAW("撤回", "T2"),
    APPROVE("审核通过", "T3"),
    REJECT("审核驳回", "T4"),
    RESUBMIT("修改后重提", "T5"),
    ABANDON("废弃处方", "T6"),
    DISCARD("作废草稿", "T7"),
    DISPENSE("核销", "T8"),
    EXPIRE("过期作废", "T9");

    private final String label;
    private final String transitionNo;

    PrescriptionAction(String label, String transitionNo) {
        this.label = label;
        this.transitionNo = transitionNo;
    }

    public String getLabel() {
        return label;
    }

    public String getTransitionNo() {
        return transitionNo;
    }
}
