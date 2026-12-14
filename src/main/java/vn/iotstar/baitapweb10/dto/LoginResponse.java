package vn.iotstar.baitapweb10.dto;

public record LoginResponse(
        String token,
        long expiresIn,
        UserProfileResponse user
) {
}
