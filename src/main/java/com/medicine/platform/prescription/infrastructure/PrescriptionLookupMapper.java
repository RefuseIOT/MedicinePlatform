package com.medicine.platform.prescription.infrastructure;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

/**
 * 处方可用性查询 Mapper：供问诊结束判断订单是否已有可用处方，只读，不改聚合。
 */
@Mapper
public interface PrescriptionLookupMapper {

    @Select("""
            SELECT COUNT(*)
            FROM prescription
            WHERE order_id = #{orderId}
              AND status IN ('PENDING_DISPENSING', 'DISPENSED')
            """)
    long countUsableByOrderId(Long orderId);

    @Select("""
            SELECT COUNT(*)
            FROM prescription
            WHERE order_id = #{orderId}
              AND status IN ('DRAFT', 'PENDING_REVIEW', 'REJECTED')
            """)
    long countUnresolvedByOrderId(Long orderId);
}
