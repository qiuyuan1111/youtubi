package com.bilimini.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record UpdateVideoRequest(
        @NotBlank(message = "视频标题不能为空")
        @Size(max = 100, message = "视频标题不能超过100个字符")
        String title,

        @Size(max = 2000, message = "视频简介不能超过2000个字符")
        String description,

        @NotNull(message = "视频分类不能为空")
        Long categoryId,

        @Size(max = 5, message = "每个视频最多选择5个标签")
        List<Long> tagIds
) {
}
