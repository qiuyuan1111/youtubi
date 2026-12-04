package com.bilimini.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UpdateProfileRequest(
        @NotBlank(message = "昵称不能为空")
        @Size(max = 30, message = "昵称不能超过30个字符")
        String nickname,

        @Size(max = 255, message = "个人简介不能超过255个字符")
        String introduction
) {
}
