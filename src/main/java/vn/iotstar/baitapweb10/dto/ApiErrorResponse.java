package vn.iotstar.baitapweb10.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.Map;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiErrorResponse(
        int status,
        String code,
        String message,
        Map<String, String> fieldErrors,
        Instant timestamp,
        String path
) {
    public static ApiErrorResponse of(int status, String code, String message, String path) {
        return new ApiErrorResponse(status, code, message, null, Instant.now(), path);
    }

    public static ApiErrorResponse ofValidation(String message, Map<String, String> fieldErrors, String path) {
        return new ApiErrorResponse(400, "VALIDATION_ERROR", message, fieldErrors, Instant.now(), path);
    }
}
