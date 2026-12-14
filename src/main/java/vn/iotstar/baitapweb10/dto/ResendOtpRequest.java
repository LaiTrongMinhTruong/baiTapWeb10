package vn.iotstar.baitapweb10.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import vn.iotstar.baitapweb10.entity.OtpPurpose;

public record ResendOtpRequest(
        @NotBlank(message = "Vui lòng nhập email.")
        @Email(message = "Email không đúng định dạng.")
        String email,

        OtpPurpose purpose
) {
}
