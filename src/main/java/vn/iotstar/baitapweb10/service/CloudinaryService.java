package vn.iotstar.baitapweb10.service;

import com.cloudinary.Cloudinary;
import com.cloudinary.utils.ObjectUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import vn.iotstar.baitapweb10.exception.ApiException;

import java.io.IOException;
import java.util.Map;
import java.util.Set;

@Slf4j
@Service
public class CloudinaryService {

    private static final long MAX_FILE_SIZE_BYTES = 5L * 1024 * 1024;
    private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
            "image/jpeg", "image/png", "image/webp", "image/gif"
    );

    private final String cloudName;
    private final String apiKey;
    private final String apiSecret;
    private final Cloudinary cloudinary;

    public CloudinaryService(
            @Value("${app.cloudinary.cloud-name:}") String cloudName,
            @Value("${app.cloudinary.api-key:}") String apiKey,
            @Value("${app.cloudinary.api-secret:}") String apiSecret) {
        this.cloudName = cloudName;
        this.apiKey = apiKey;
        this.apiSecret = apiSecret;
        if (isConfigured()) {
            this.cloudinary = new Cloudinary(ObjectUtils.asMap(
                    "cloud_name", cloudName,
                    "api_key", apiKey,
                    "api_secret", apiSecret,
                    "secure", true
            ));
        } else {
            this.cloudinary = null;
        }
    }

    public boolean isConfigured() {
        return cloudName != null && !cloudName.isBlank()
                && apiKey != null && !apiKey.isBlank()
                && apiSecret != null && !apiSecret.isBlank();
    }

    public String uploadAvatar(MultipartFile file, Long userId) {
        if (!isConfigured() || cloudinary == null) {
            throw new ApiException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "CLOUDINARY_NOT_CONFIGURED",
                    "Dịch vụ lưu trữ ảnh Cloudinary chưa được cấu hình. Vui lòng kiểm tra application-local.properties."
            );
        }

        if (file == null || file.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "FILE_EMPTY",
                    "Vui lòng chọn một tệp ảnh để tải lên.");
        }

        if (file.getSize() > MAX_FILE_SIZE_BYTES) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "FILE_TOO_LARGE",
                    "Ảnh đại diện không được vượt quá 5MB.");
        }

        String contentType = file.getContentType();
        if (contentType == null || !ALLOWED_CONTENT_TYPES.contains(contentType.toLowerCase())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_FILE_TYPE",
                    "Chỉ hỗ trợ định dạng ảnh JPG, PNG, WebP hoặc GIF.");
        }

        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> result = cloudinary.uploader().upload(
                    file.getBytes(),
                    ObjectUtils.asMap(
                            "folder", "vaulta/avatars",
                            "public_id", "user_" + userId + "_" + System.currentTimeMillis(),
                            "resource_type", "image",
                            "overwrite", true
                    )
            );
            Object secureUrl = result.get("secure_url");
            if (secureUrl == null) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, "UPLOAD_FAILED",
                        "Không nhận được đường dẫn ảnh từ Cloudinary.");
            }
            return secureUrl.toString();
        } catch (IOException e) {
            log.error("Cloudinary upload failed for userId={}: {}", userId, e.getMessage());
            throw new ApiException(HttpStatus.BAD_GATEWAY, "UPLOAD_FAILED",
                    "Tải ảnh lên Cloudinary thất bại. Vui lòng thử lại sau.");
        }
    }
}
