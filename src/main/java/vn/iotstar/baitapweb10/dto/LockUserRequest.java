package vn.iotstar.baitapweb10.dto;

import jakarta.validation.constraints.NotNull;

public record LockUserRequest(
        @NotNull(message = "Trạng thái khóa không được để trống.")
        Boolean locked
) {
}
