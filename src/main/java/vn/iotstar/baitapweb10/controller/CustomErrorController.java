package vn.iotstar.baitapweb10.controller;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.web.servlet.error.ErrorController;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;
import vn.iotstar.baitapweb10.dto.ApiErrorResponse;

@Controller
public class CustomErrorController implements ErrorController {

    @RequestMapping(value = "/error", produces = MediaType.TEXT_HTML_VALUE)
    public String handleErrorHtml(HttpServletRequest request) {
        int status = resolveStatus(request);
        return switch (status) {
            case 401 -> "error/401";
            case 403 -> "error/403";
            case 404 -> "error/404";
            default -> "error/500";
        };
    }

    @RequestMapping("/error")
    public ResponseEntity<ApiErrorResponse> handleErrorJson(HttpServletRequest request) {
        int status = resolveStatus(request);
        HttpStatus httpStatus = HttpStatus.resolve(status);
        if (httpStatus == null) {
            httpStatus = HttpStatus.INTERNAL_SERVER_ERROR;
        }
        String path = (String) request.getAttribute(RequestDispatcher.ERROR_REQUEST_URI);
        if (path == null) {
            path = request.getRequestURI();
        }
        String message = switch (status) {
            case 401 -> "Bạn cần đăng nhập để truy cập tài nguyên này.";
            case 403 -> "Bạn không có quyền truy cập tài nguyên này.";
            case 404 -> "Không tìm thấy tài nguyên yêu cầu.";
            default -> "Đã xảy ra lỗi hệ thống. Vui lòng thử lại sau.";
        };
        return ResponseEntity.status(httpStatus)
                .body(ApiErrorResponse.of(httpStatus.value(), httpStatus.name(), message, path));
    }

    private int resolveStatus(HttpServletRequest request) {
        Object statusAttr = request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
        if (statusAttr instanceof Integer code) {
            return code;
        }
        if (statusAttr != null) {
            try {
                return Integer.parseInt(statusAttr.toString());
            } catch (NumberFormatException ignored) {
                return 500;
            }
        }
        return 500;
    }
}
