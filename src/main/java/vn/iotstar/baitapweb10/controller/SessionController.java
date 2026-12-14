package vn.iotstar.baitapweb10.controller;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.iotstar.baitapweb10.dto.MessageResponse;
import vn.iotstar.baitapweb10.dto.SessionResponse;
import vn.iotstar.baitapweb10.entity.User;
import vn.iotstar.baitapweb10.service.JwtService;
import vn.iotstar.baitapweb10.service.TokenManagementService;
import vn.iotstar.baitapweb10.util.CookieUtil;

import java.util.List;

@RestController
@RequestMapping("/api/sessions")
@RequiredArgsConstructor
public class SessionController {

    private final TokenManagementService tokenManagementService;
    private final JwtService jwtService;
    private final CookieUtil cookieUtil;

    @GetMapping
    public ResponseEntity<List<SessionResponse>> getActiveSessions(
            @AuthenticationPrincipal User currentUser,
            HttpServletRequest request) {
        String bearer = cookieUtil.extractBearerToken(request);
        String currentSid = bearer != null ? jwtService.extractSessionId(bearer) : null;
        return ResponseEntity.ok(tokenManagementService.listActiveSessions(currentUser.getId(), currentSid));
    }

    @DeleteMapping("/{sessionId}")
    public ResponseEntity<MessageResponse> revokeSession(
            @AuthenticationPrincipal User currentUser,
            @PathVariable Long sessionId) {
        tokenManagementService.revokeUserSession(currentUser.getId(), sessionId);
        return ResponseEntity.ok(new MessageResponse("Đã đóng phiên đăng nhập trên thiết bị này."));
    }
}
