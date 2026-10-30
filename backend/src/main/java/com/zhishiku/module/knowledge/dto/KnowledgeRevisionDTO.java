package com.zhishiku.module.knowledge.dto;

import jakarta.validation.constraints.NotBlank;

public record KnowledgeRevisionDTO(@NotBlank String revision) { }
