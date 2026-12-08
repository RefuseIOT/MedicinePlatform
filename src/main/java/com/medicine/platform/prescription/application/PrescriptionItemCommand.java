package com.medicine.platform.prescription.application;

/**
 * 处方明细用例输入。药品名称/规格/单价快照由应用层从 catalog 解析，请求体不传。
 */
public record PrescriptionItemCommand(Long drugId, int quantity, String dosage, int days) {
}
