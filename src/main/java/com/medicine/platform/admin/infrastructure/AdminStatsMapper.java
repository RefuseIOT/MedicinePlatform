package com.medicine.platform.admin.infrastructure;

import java.time.LocalDateTime;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 统计查询 MyBatis Mapper：全部用 COUNT / GROUP BY 聚合，不把全表拉回内存。
 */
@Mapper
public interface AdminStatsMapper {

    @Select("""
            SELECT COUNT(*)
            FROM consultation_order
            WHERE created_at >= #{from} AND created_at < #{to}
            """)
    long countOrders(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    @Select("""
            SELECT status, COUNT(*) AS cnt
            FROM consultation_order
            WHERE created_at >= #{from} AND created_at < #{to}
            GROUP BY status
            """)
    List<StatusCountRow> countOrdersByStatus(@Param("from") LocalDateTime from,
                                             @Param("to") LocalDateTime to);

    @Select("""
            SELECT COUNT(*)
            FROM prescription
            WHERE created_at >= #{from} AND created_at < #{to}
            """)
    long countPrescriptions(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    @Select("""
            SELECT status, COUNT(*) AS cnt
            FROM prescription
            WHERE created_at >= #{from} AND created_at < #{to}
            GROUP BY status
            """)
    List<StatusCountRow> countPrescriptionsByStatus(@Param("from") LocalDateTime from,
                                                    @Param("to") LocalDateTime to);
}
