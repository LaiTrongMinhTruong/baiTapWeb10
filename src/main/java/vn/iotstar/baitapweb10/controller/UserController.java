package vn.iotstar.baitapweb10.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import vn.iotstar.baitapweb10.dto.ChangePasswordRequest;
import vn.iotstar.baitapweb10.dto.MessageResponse;
import vn.iotstar.baitapweb10.dto.UpdateProfileRequest;
import vn.iotstar.baitapweb10.dto.UserProfileResponse;
import vn.iotstar.baitapweb10.entity.User;
import vn.iotstar.baitapweb10.service.UserService;
import vn.iotstar.baitapweb10.util.CookieUtil;

import java.util.List;

@RestController
@RequestMapping("/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;
    private final CookieUtil cookieUtil;

    @GetMapping("/me")
    public ResponseEntity<UserProfileResponse> authenticatedUser(@AuthenticationPrincipal User currentUser) {
        return ResponseEntity.ok(userService.getProfile(currentUser));
    }

    @GetMapping
    public ResponseEntity<List<UserProfileResponse>> allUsers() {
        return ResponseEntity.ok(userService.getAllUsers());
    }

    @PutMapping("/me")
    public ResponseEntity<UserProfileResponse> updateProfile(
            @AuthenticationPrincipal User currentUser,
            @Valid @RequestBody UpdateProfileRequest request) {
        return ResponseEntity.ok(userService.updateProfile(currentUser, request));
    }

    @PostMapping(value = "/me/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<UserProfileResponse> uploadAvatar(
            @AuthenticationPrincipal User currentUser,
            @RequestParam("file") MultipartFile file) {
        return ResponseEntity.ok(userService.uploadAvatar(currentUser, file));
    }

    @PostMapping("/me/change-password")
    public ResponseEntity<MessageResponse> changePassword(
            @AuthenticationPrincipal User currentUser,
            @Valid @RequestBody ChangePasswordRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse) {
        String bearer = cookieUtil.extractBearerToken(httpRequest);
        userService.changePassword(currentUser, request, bearer);
        cookieUtil.clearRefreshCookie(httpResponse);
        return ResponseEntity.ok(new MessageResponse(
                "Đổi mật khẩu thành công. Toàn bộ phiên đăng nhập đã được đóng, vui lòng đăng nhập lại."));
    }
}
