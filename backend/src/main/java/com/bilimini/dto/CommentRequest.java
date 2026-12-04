package com.bilimini.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CommentRequest(
        @NotBlank(message = "评论内容不能为空")
        @Size(max = 500, message = "评论不能超过500个字符")
        String content,
        Long parentId
) {
}

