package com.bilimini.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record DanmakuRequest(
        @NotBlank(message = "弹幕内容不能为空")
        @Size(max = 100, message = "弹幕不能超过100个字符")
        String content,
        @NotNull(message = "弹幕时间不能为空")
        @DecimalMin(value = "0", message = "弹幕时间不能为负数")
        Double time,
        Integer color
) {
}
