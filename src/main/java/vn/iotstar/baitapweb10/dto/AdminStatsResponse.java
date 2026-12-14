package vn.iotstar.baitapweb10.dto;

public record AdminStatsResponse(
        long totalUsers,
        long lockedUsers,
        long activeRefreshTokens,
        long revokedRefreshTokens,
        long blacklistedAccessTokens
) {
}
