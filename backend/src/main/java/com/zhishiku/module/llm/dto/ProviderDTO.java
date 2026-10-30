package com.zhishiku.module.llm.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ProviderDTO {
    private Long id;
    @NotBlank(message = "请填写供应商名称")
    @Size(max = 64, message = "名称最多 64 个字")
    private String name;
    @NotBlank(message = "请选择接口协议")
    @Pattern(regexp = "chat|responses|anthropic|qwen_omni", message = "接口协议不正确")
    private String protocol;
    @NotBlank(message = "请填写接口地址")
    @Pattern(regexp = "^https?://.+", message = "接口地址需以 http:// 或 https:// 开头")
    @Size(max = 8192, message = "接口地址过长")
    private String baseUrl;
    /** 编辑时留空表示不修改 */
    @Size(max = 16384, message = "密钥内容过长")
    private String apiKey;
    @Size(max = com.zhishiku.common.util.TextLimits.CONTENT_CHARS, message = "备注内容过长")
    private String remark;
    @Size(max = 50, message = "指定模型最多 50 个")
    private java.util.List<@NotBlank @Size(max = 512) String> modelIds;
}
