package com.zhishiku.module.knowledge.dto;

import jakarta.validation.constraints.*;

public record KnowledgeRenameDTO(@NotBlank String name, @NotBlank String revision) { }
