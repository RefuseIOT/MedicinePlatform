package com.medicine.platform.admin.interfaces;

import java.util.List;

import com.medicine.platform.admin.application.AdminStatsService;
import com.medicine.platform.admin.application.AuditEntry;
import com.medicine.platform.admin.application.StatsOverview;
import com.medicine.platform.admin.interfaces.dto.OperationLogVO;
import com.medicine.platform.common.api.ApiResponse;
import com.medicine.platform.common.api.PageResponse;
import com.medicine.platform.common.security.CurrentUser;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 管理员统计与审计日志接口。
 */
@RestController
@RequestMapping("/api/v1/admin")
public class AdminStatsController {

    private final AdminStatsService adminStatsService;

    public AdminStatsController(AdminStatsService adminStatsService) {
        this.adminStatsService = adminStatsService;
    }

    /**
     * 查询统计概览。
     */
    @GetMapping("/stats/overview")
    public ApiResponse<StatsOverview> overview(@RequestParam(required = false) String from,
                                               @RequestParam(required = false) String to,
                                               @AuthenticationPrincipal CurrentUser currentUser) {
        return ApiResponse.ok(adminStatsService.getOverview(currentUser, from, to));
    }

    /**
     * 分页查询审计日志。
     */
    @GetMapping("/audit-logs")
    public ApiResponse<PageResponse<OperationLogVO>> auditLogs(
            @RequestParam(required = false) String action,
            @RequestParam(required = false) String actorRole,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size,
            @AuthenticationPrincipal CurrentUser currentUser) {
        PageResponse<AuditEntry> result = adminStatsService.listAuditLogs(
                currentUser, action, actorRole, from, to, page, size);
        List<OperationLogVO> items = result.items().stream().map(OperationLogVO::from).toList();
        return ApiResponse.ok(PageResponse.of(items, result.page(), result.size(), result.total()));
    }
}
