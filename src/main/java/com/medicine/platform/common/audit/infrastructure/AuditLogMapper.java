package com.medicine.platform.common.audit.infrastructure;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;

/**
 * operation_log 的 MyBatis Mapper。只提供 INSERT，不提供 UPDATE/DELETE。
 */
@Mapper
public interface AuditLogMapper {

    @Insert("""
            INSERT INTO operation_log
                (trace_id, operator_id, actor_role, action, target_type, target_id, result,
                 client_ip, user_agent, detail, created_at)
            VALUES
                (#{traceId}, #{operatorId}, #{actorRole}, #{action}, #{targetType}, #{targetId},
                 #{result}, #{clientIp}, #{userAgent}, #{detail}, #{createdAt})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(AuditLogRow row);
}
