package com.bilimini.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record ProgressRequest(
        @NotNull(message = "播放进度不能为空")
        @Min(value = 0, message = "播放进度不能小于0") Integer progress
) {
}
