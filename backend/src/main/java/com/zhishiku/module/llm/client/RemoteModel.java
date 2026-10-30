package com.zhishiku.module.llm.client;

/**
 * 供应商「模型列表」接口返回的一个模型
 *
 * @param contextLength 部分供应商（如 OpenRouter）会返回，没有则为 null
 */
public record RemoteModel(String id, String name, Integer contextLength) {
}
