package vn.iotstar.baitapweb10.dto;

import java.time.Instant;

public record SessionResponse(
        Long id,
        String deviceLabel,
        String ipAddress,
        Instant issuedAt,
        Instant lastUsedAt,
        Instant expiresAt,
        boolean current
) {
}
