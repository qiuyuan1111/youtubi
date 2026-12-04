package com.bilimini.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank(message = "用户名不能为空")
        @Size(min = 3, max = 20, message = "用户名长度应为3至20个字符")
        String username,

        @NotBlank(message = "密码不能为空")
        @Size(min = 6, max = 50, message = "密码长度应为6至50个字符")
        String password,

        @NotBlank(message = "昵称不能为空")
        @Size(max = 30, message = "昵称不能超过30个字符")
        String nickname
) {
}

