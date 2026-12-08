package com.medicine.platform.admin.infrastructure;

import java.time.LocalDateTime;
import java.util.List;

import com.medicine.platform.common.audit.infrastructure.AuditLogRow;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 审计日志查询 MyBatis Mapper。detail 以字符串读出，由端口实现反序列化为 JSON 对象。
 */
@Mapper
public interface AdminAuditLogMapper {

    @Select("""
            SELECT id, trace_id, operator_id, actor_role, action, target_type, target_id, result,
                   client_ip, user_agent, detail, created_at
            FROM operation_log
            WHERE (#{action} IS NULL OR action = #{action})
              AND (#{actorRole} IS NULL OR actor_role = #{actorRole})
              AND created_at >= #{from}
              AND created_at < #{to}
            ORDER BY created_at DESC, id DESC
            LIMIT #{limit} OFFSET #{offset}
            """)
    List<AuditLogRow> list(@Param("action") String action, @Param("actorRole") String actorRole,
                           @Param("from") LocalDateTime from, @Param("to") LocalDateTime to,
                           @Param("offset") int offset, @Param("limit") int limit);

    @Select("""
            SELECT COUNT(*)
            FROM operation_log
            WHERE (#{action} IS NULL OR action = #{action})
              AND (#{actorRole} IS NULL OR actor_role = #{actorRole})
              AND created_at >= #{from}
              AND created_at < #{to}
            """)
    long count(@Param("action") String action, @Param("actorRole") String actorRole,
               @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);
}
