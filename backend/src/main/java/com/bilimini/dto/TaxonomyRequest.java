package com.bilimini.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record TaxonomyRequest(
        @NotBlank(message = "名称不能为空")
        @Size(max = 50, message = "名称不能超过50个字符")
        String name,
        Integer status,
        Integer sortOrder
) {
}
