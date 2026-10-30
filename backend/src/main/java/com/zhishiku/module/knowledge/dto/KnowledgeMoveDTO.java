package com.zhishiku.module.knowledge.dto;

import jakarta.validation.constraints.*;

public record KnowledgeMoveDTO(String parentKey, @NotBlank String revision) { }
