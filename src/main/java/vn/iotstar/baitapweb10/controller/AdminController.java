package vn.iotstar.baitapweb10.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.iotstar.baitapweb10.dto.AdminStatsResponse;
import vn.iotstar.baitapweb10.dto.AdminTokenResponse;
import vn.iotstar.baitapweb10.dto.LockUserRequest;
import vn.iotstar.baitapweb10.dto.MessageResponse;
import vn.iotstar.baitapweb10.dto.PageResponse;
import vn.iotstar.baitapweb10.dto.UserProfileResponse;
import vn.iotstar.baitapweb10.entity.User;
import vn.iotstar.baitapweb10.service.AdminService;

@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminController {

    private final AdminService adminService;

    @GetMapping("/stats")
    public ResponseEntity<AdminStatsResponse> getStats() {
        return ResponseEntity.ok(adminService.getStats());
    }

    @GetMapping("/users")
    public ResponseEntity<PageResponse<UserProfileResponse>> listUsers(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ResponseEntity.ok(adminService.listUsers(keyword, page, size));
    }

    @PatchMapping("/users/{id}/lock")
    public ResponseEntity<UserProfileResponse> setUserLocked(
            @AuthenticationPrincipal User currentAdmin,
            @PathVariable Long id,
            @Valid @RequestBody LockUserRequest request) {
        return ResponseEntity.ok(adminService.setUserLocked(currentAdmin.getId(), id, request.locked()));
    }

    @GetMapping("/tokens")
    public ResponseEntity<PageResponse<AdminTokenResponse>> listTokens(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "ALL") String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "15") int size) {
        return ResponseEntity.ok(adminService.listTokens(keyword, status, page, size));
    }

    @DeleteMapping("/tokens/{id}")
    public ResponseEntity<MessageResponse> revokeToken(@PathVariable Long id) {
        adminService.revokeTokenById(id);
        return ResponseEntity.ok(new MessageResponse("Đã thu hồi token thành công."));
    }

    @DeleteMapping("/users/{id}/tokens")
    public ResponseEntity<MessageResponse> revokeAllUserTokens(@PathVariable Long id) {
        int count = adminService.revokeAllTokensForUser(id);
        return ResponseEntity.ok(new MessageResponse(
                "Đã thu hồi " + count + " phiên đăng nhập đang hoạt động của người dùng."));
    }
}
