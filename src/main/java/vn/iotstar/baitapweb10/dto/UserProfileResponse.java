package vn.iotstar.baitapweb10.dto;

import vn.iotstar.baitapweb10.entity.User;

import java.time.Instant;

public record UserProfileResponse(
        Long id,
        String fullName,
        String email,
        String phone,
        String avatarUrl,
        String role,
        boolean emailVerified,
        boolean locked,
        Instant createdAt,
        Instant updatedAt,
        long activeSessionsCount
) {
    public static UserProfileResponse from(User user, long activeSessionsCount) {
        return new UserProfileResponse(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getPhone(),
                user.getAvatarUrl(),
                user.getRole().name(),
                user.isEmailVerified(),
                user.isLocked(),
                user.getCreatedAt(),
                user.getUpdatedAt(),
                activeSessionsCount
        );
    }
}
