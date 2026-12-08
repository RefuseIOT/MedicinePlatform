package com.medicine.platform.prescription.infrastructure;

import java.util.List;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Select;

/**
 * prescription_flow_record 的 MyBatis Mapper。action/from_status/to_status 由默认
 * EnumTypeHandler 按枚举名读写。
 */
@Mapper
public interface PrescriptionFlowRecordMapper {

    @Insert("""
            INSERT INTO prescription_flow_record
                (prescription_id, action, from_status, to_status, operator_id, reason, created_at)
            VALUES
                (#{prescriptionId}, #{action}, #{fromStatus}, #{toStatus}, #{operatorId}, #{reason}, #{createdAt})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int append(PrescriptionFlowRecordRow row);

    @Select("""
            SELECT id, prescription_id, action, from_status, to_status, operator_id, reason, created_at
            FROM prescription_flow_record
            WHERE prescription_id = #{prescriptionId}
            ORDER BY created_at ASC, id ASC
            """)
    List<PrescriptionFlowRecordRow> listByPrescriptionId(Long prescriptionId);
}
