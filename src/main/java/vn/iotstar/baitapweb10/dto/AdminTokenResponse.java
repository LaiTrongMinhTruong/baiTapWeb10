package vn.iotstar.baitapweb10.dto;

import vn.iotstar.baitapweb10.entity.RefreshToken;

import java.time.Instant;

public record AdminTokenResponse(
        Long id,
        Long userId,
        String userFullName,
        String userEmail,
        String familyId,
        String deviceLabel,
        String ipAddress,
        Instant issuedAt,
        Instant lastUsedAt,
        Instant expiresAt,
        Instant revokedAt,
        String revokedReason,
        String status
) {
    public static AdminTokenResponse from(RefreshToken token, Instant now) {
        String status;
        if (token.isRevoked()) {
            status = "REVOKED";
        } else if (token.isExpired(now)) {
            status = "EXPIRED";
        } else {
            status = "ACTIVE";
        }

        return new AdminTokenResponse(
                token.getId(),
                token.getUser().getId(),
                token.getUser().getFullName(),
                token.getUser().getEmail(),
                token.getFamilyId(),
                token.getDeviceLabel(),
                token.getIpAddress(),
                token.getIssuedAt(),
                token.getLastUsedAt(),
                token.getExpiresAt(),
                token.getRevokedAt(),
                token.getRevokedReason() != null ? token.getRevokedReason().name() : null,
                status
        );
    }
}
