package vn.iotstar.baitapweb10.service;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import vn.iotstar.baitapweb10.dto.ChangePasswordRequest;
import vn.iotstar.baitapweb10.dto.UpdateProfileRequest;
import vn.iotstar.baitapweb10.dto.UserProfileResponse;
import vn.iotstar.baitapweb10.entity.RevokeReason;
import vn.iotstar.baitapweb10.entity.User;
import vn.iotstar.baitapweb10.exception.ApiException;
import vn.iotstar.baitapweb10.repository.RefreshTokenRepository;
import vn.iotstar.baitapweb10.repository.UserRepository;

import java.time.Instant;
import java.util.List;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final CloudinaryService cloudinaryService;
    private final TokenManagementService tokenManagementService;

    @Transactional(readOnly = true)
    public UserProfileResponse getProfile(User user) {
        User fresh = userRepository.findById(user.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "Không tìm thấy người dùng."));
        long activeCount = refreshTokenRepository
                .countByUserIdAndRevokedAtIsNullAndExpiresAtAfter(fresh.getId(), Instant.now());
        return UserProfileResponse.from(fresh, activeCount);
    }

    @Transactional(readOnly = true)
    public List<UserProfileResponse> getAllUsers() {
        Instant now = Instant.now();
        return userRepository.findAll().stream()
                .map(u -> UserProfileResponse.from(
                        u,
                        refreshTokenRepository.countByUserIdAndRevokedAtIsNullAndExpiresAtAfter(u.getId(), now)))
                .toList();
    }

    @Transactional
    public UserProfileResponse updateProfile(User currentUser, UpdateProfileRequest request) {
        User user = userRepository.findById(currentUser.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "Không tìm thấy người dùng."));

        user.setFullName(request.fullName().trim());
        String phone = request.phone() == null ? null : request.phone().trim();
        user.setPhone(phone != null && phone.isEmpty() ? null : phone);
        User saved = userRepository.save(user);

        long activeCount = refreshTokenRepository
                .countByUserIdAndRevokedAtIsNullAndExpiresAtAfter(saved.getId(), Instant.now());
        return UserProfileResponse.from(saved, activeCount);
    }

    @Transactional
    public UserProfileResponse uploadAvatar(User currentUser, MultipartFile file) {
        User user = userRepository.findById(currentUser.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "Không tìm thấy người dùng."));

        String avatarUrl = cloudinaryService.uploadAvatar(file, user.getId());
        user.setAvatarUrl(avatarUrl);
        User saved = userRepository.save(user);

        long activeCount = refreshTokenRepository
                .countByUserIdAndRevokedAtIsNullAndExpiresAtAfter(saved.getId(), Instant.now());
        return UserProfileResponse.from(saved, activeCount);
    }

    @Transactional
    public void changePassword(User currentUser, ChangePasswordRequest request, String currentAccessToken) {
        if (!request.newPassword().equals(request.confirmPassword())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PASSWORD_MISMATCH",
                    "Mật khẩu xác nhận không khớp.");
        }

        User user = userRepository.findById(currentUser.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "Không tìm thấy người dùng."));

        if (!passwordEncoder.matches(request.currentPassword(), user.getPassword())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "CURRENT_PASSWORD_INVALID",
                    "Mật khẩu hiện tại không chính xác.");
        }

        if (passwordEncoder.matches(request.newPassword(), user.getPassword())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PASSWORD_SAME_AS_OLD",
                    "Mật khẩu mới phải khác mật khẩu hiện tại.");
        }

        user.setPassword(passwordEncoder.encode(request.newPassword()));
        userRepository.save(user);

        tokenManagementService.revokeAllForUser(user.getId(), RevokeReason.PASSWORD_CHANGED);
        tokenManagementService.blacklistAccessToken(currentAccessToken, user, RevokeReason.PASSWORD_CHANGED.name());
    }
}
