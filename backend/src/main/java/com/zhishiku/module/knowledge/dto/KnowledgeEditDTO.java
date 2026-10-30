package com.zhishiku.module.knowledge.dto;

import jakarta.validation.constraints.*;
import java.util.List;

public record KnowledgeEditDTO(@NotBlank @Size(max=128) String name, @Size(max=2000000) String description,
                               @Size(max=100) List<@NotBlank @Size(max=4096) String> tags,
                               @NotNull @Size(max=2000000) String content, @NotBlank String version) { }
