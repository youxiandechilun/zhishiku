package com.zhishiku.module.knowledge.dto;

import jakarta.validation.constraints.*;

public record KnowledgeCreateDTO(@NotBlank String name, String parentKey, @NotBlank String revision) { }
