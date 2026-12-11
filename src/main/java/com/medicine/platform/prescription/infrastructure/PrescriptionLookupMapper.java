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

    /**
     * 仍会阻塞结束问诊的处方数。
     *
     * <p>同一订单允许存在多张处方（例如第一次被驳回后重新开方）。只要订单上已经有一张
     * 审核通过或已核销的可用处方，历史草稿/驳回单就不再阻塞结束问诊——否则医生会卡在
     * 「药师已经通过了处方，却因为早先的驳回单一直结束不了问诊」。
     * 只有订单还没有任何可用处方时，未完成处方才需要先处理。</p>
     */
    @Select("""
            SELECT COUNT(*)
            FROM prescription p
            WHERE p.order_id = #{orderId}
              AND p.status IN ('DRAFT', 'PENDING_REVIEW', 'REJECTED')
              AND NOT EXISTS (
                  SELECT 1
                  FROM prescription u
                  WHERE u.order_id = #{orderId}
                    AND u.status IN ('PENDING_DISPENSING', 'DISPENSED')
              )
            """)
    long countUnresolvedByOrderId(Long orderId);
}
