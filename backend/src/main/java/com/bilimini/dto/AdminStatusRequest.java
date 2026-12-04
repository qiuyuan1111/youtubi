package com.bilimini.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record AdminStatusRequest(
        @NotNull(message = "状态不能为空")
        @Min(value = 0, message = "状态值不能小于0")
        @Max(value = 2, message = "状态值不能大于2")
        Integer status
) {
}
