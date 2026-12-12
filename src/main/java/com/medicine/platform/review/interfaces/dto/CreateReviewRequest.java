package com.medicine.platform.review.interfaces.dto;

import java.util.List;
import java.util.Map;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 提交医生评价请求体。分类星级与标签可为空；总分必填 1～5。
 */
public record CreateReviewRequest(
        @NotNull(message = "请选择评分")
        @Min(value = 1, message = "评分最低 1 星")
        @Max(value = 5, message = "评分最高 5 星")
        Integer rating,

        Map<String, Integer> dimensions,

        @Size(max = 5, message = "评价标签最多 5 个")
        List<@Size(max = 20, message = "单个标签不能超过 20 字") String> tags,

        @Size(max = 500, message = "评价内容不能超过 500 字")
        String comment,

        Boolean anonymous) {
}
