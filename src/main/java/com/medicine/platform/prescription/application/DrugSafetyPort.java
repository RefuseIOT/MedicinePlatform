package com.medicine.platform.prescription.application;

import java.util.Optional;

import com.medicine.platform.prescription.domain.DrugSafety;

/**
 * 药品安全属性读取端口（读模型）。
 *
 * <p>机器预审只需要几个只读字段，没必要为此改动 {@code Drug} 聚合的 reconstitute 签名。</p>
 */
public interface DrugSafetyPort {

    Optional<DrugSafety> find(Long drugId);
}
