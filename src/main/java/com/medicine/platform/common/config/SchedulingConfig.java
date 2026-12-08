package com.medicine.platform.common.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 开启定时任务。当前由 consultation 模块的订单超时任务使用：
 * 待支付超过 30 分钟、待接诊超过 24 小时的订单由系统取消。
 */
@Configuration
@EnableScheduling
public class SchedulingConfig {
}
