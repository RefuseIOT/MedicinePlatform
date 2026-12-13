package com.medicine.platform.admin.infrastructure;

import java.time.LocalDateTime;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 审计日志查询 MyBatis Mapper。detail 以字符串读出，由端口实现反序列化为 JSON 对象。
 */
@Mapper
public interface AdminAuditLogMapper {

    @Select("""
            SELECT l.id, l.trace_id, l.operator_id, u.name AS operator_name, l.actor_role,
                   l.action, l.target_type, l.target_id, l.result, l.client_ip, l.user_agent,
                   l.detail, l.created_at
            FROM operation_log l
            LEFT JOIN sys_user u ON u.id = l.operator_id
            WHERE (#{action} IS NULL OR l.action = #{action})
              AND (#{actorRole} IS NULL OR l.actor_role = #{actorRole})
              AND l.created_at >= #{from}
              AND l.created_at < #{to}
            ORDER BY l.created_at DESC, l.id DESC
            LIMIT #{limit} OFFSET #{offset}
            """)
    List<AdminAuditRow> list(@Param("action") String action, @Param("actorRole") String actorRole,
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
