package com.medicine.platform.consultation.infrastructure;

import java.util.List;

import com.medicine.platform.consultation.domain.ConsultationMessage;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * consultation_message 的 MyBatis Mapper。message_type 由默认 EnumTypeHandler 按枚举名读写。
 */
@Mapper
public interface MessageMapper {

    @Insert("""
            INSERT INTO consultation_message
                (order_id, sender_id, message_type, content, sent_at)
            VALUES
                (#{orderId}, #{senderId}, #{messageType}, #{content}, #{sentAt})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int append(ConsultationMessage message);

    @Select("""
            SELECT id, order_id, sender_id, message_type, content, sent_at
            FROM consultation_message
            WHERE order_id = #{orderId}
            ORDER BY sent_at ASC, id ASC
            LIMIT #{limit} OFFSET #{offset}
            """)
    List<ConsultationMessage> listByOrderId(@Param("orderId") Long orderId,
                                            @Param("offset") int offset,
                                            @Param("limit") int limit);

    @Select("""
            SELECT COUNT(*)
            FROM consultation_message
            WHERE order_id = #{orderId}
            """)
    long countByOrderId(@Param("orderId") Long orderId);

    @Select("""
            <script>
            SELECT id, order_id, sender_id, message_type, content, sent_at
            FROM consultation_message
            WHERE order_id = #{orderId}
            <if test="cursor != null">
              AND (sent_at, id)
              <choose><when test="forward">&gt;</when><otherwise>&lt;</otherwise></choose>
              (SELECT sent_at, id FROM consultation_message WHERE order_id = #{orderId} AND id = #{cursor})
            </if>
            ORDER BY
            <choose><when test="forward">sent_at ASC, id ASC</when><otherwise>sent_at DESC, id DESC</otherwise></choose>
            LIMIT #{limit}
            </script>
            """)
    List<ConsultationMessage> window(@Param("orderId") Long orderId, @Param("cursor") Long cursor,
                                     @Param("forward") boolean forward, @Param("limit") int limit);
}
