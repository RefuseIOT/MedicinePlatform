package com.medicine.platform.admin.interfaces;

import java.util.List;

import com.medicine.platform.admin.application.UserAdminService;
import com.medicine.platform.admin.interfaces.dto.AdminResetPasswordRequest;
import com.medicine.platform.admin.interfaces.dto.AdminUserCreateRequest;
import com.medicine.platform.admin.interfaces.dto.AdminUserStatusRequest;
import com.medicine.platform.common.api.ApiResponse;
import com.medicine.platform.common.api.PageResponse;
import com.medicine.platform.common.security.CurrentUser;
import com.medicine.platform.identity.domain.User;
import com.medicine.platform.identity.interfaces.dto.UserVO;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 管理员账号维护接口。
 */
@RestController
@RequestMapping("/api/v1/admin/users")
public class AdminUserController {

    private final UserAdminService userAdminService;

    public AdminUserController(UserAdminService userAdminService) {
        this.userAdminService = userAdminService;
    }

    /**
     * 分页查询用户。
     */
    @GetMapping
    public ApiResponse<PageResponse<UserVO>> list(
            @RequestParam(required = false) String role,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size,
            @AuthenticationPrincipal CurrentUser currentUser) {
        PageResponse<User> result = userAdminService.listUsers(currentUser, role, status, keyword, page, size);
        List<UserVO> items = result.items().stream().map(UserVO::from).toList();
        return ApiResponse.ok(PageResponse.of(items, result.page(), result.size(), result.total()));
    }

    /**
     * 创建账号。
     */
    @PostMapping
    public ResponseEntity<ApiResponse<UserVO>> create(@Valid @RequestBody AdminUserCreateRequest request,
                                                      @AuthenticationPrincipal CurrentUser currentUser) {
        User user = userAdminService.createUser(
                currentUser, request.phone(), request.password(), request.name(), request.role(),
                request.departmentId(), request.title(), request.specialty(), request.consultationFee(),
                request.introduction(), request.online());
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(UserVO.from(user)));
    }

    /**
     * 修改账号状态。
     */
    @PatchMapping("/{id}/status")
    public ApiResponse<Void> updateStatus(@PathVariable Long id,
                                          @Valid @RequestBody AdminUserStatusRequest request,
                                          @AuthenticationPrincipal CurrentUser currentUser) {
        userAdminService.updateStatus(currentUser, id, request.status());
        return ApiResponse.ok();
    }

    /**
     * 重置密码。
     */
    @PostMapping("/{id}/reset-password")
    public ResponseEntity<Void> resetPassword(@PathVariable Long id,
                                              @Valid @RequestBody AdminResetPasswordRequest request,
                                              @AuthenticationPrincipal CurrentUser currentUser) {
        userAdminService.resetPassword(currentUser, id, request.newPassword());
        return ResponseEntity.noContent().build();
    }
}
