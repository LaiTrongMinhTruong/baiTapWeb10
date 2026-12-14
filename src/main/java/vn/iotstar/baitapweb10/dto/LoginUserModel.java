package vn.iotstar.baitapweb10.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record LoginUserModel(
        @NotBlank(message = "Vui lòng nhập địa chỉ email.")
        @Email(message = "Địa chỉ email không đúng định dạng.")
        String email,

        @NotBlank(message = "Vui lòng nhập mật khẩu.")
        String password
) {
}
