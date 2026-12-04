package com.bilimini.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record UpdateTagsRequest(
        @NotNull(message = "标签列表不能为空")
        @Size(max = 5, message = "每个视频最多选择5个标签")
        List<Long> tagIds
) {
}
