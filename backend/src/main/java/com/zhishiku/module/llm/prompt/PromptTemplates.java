package com.zhishiku.module.llm.prompt;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 提示词模板：resources/prompts/{name}.md，占位符写作 {{key}}
 */
@Component
public class PromptTemplates {

    public static final String ANALYZE = "analyze";
    public static final String DISTILL = "distill";
    public static final String CLUSTER = "cluster";
    public static final String CREATE = "create";

    private final Map<String, String> cache = new ConcurrentHashMap<>();

    public String render(String name, Map<String, ?> vars) {
        String tpl = cache.computeIfAbsent(name, PromptTemplates::load);
        for (Map.Entry<String, ?> e : vars.entrySet()) {
            tpl = tpl.replace("{{" + e.getKey() + "}}", String.valueOf(e.getValue()));
        }
        return tpl;
    }

    public String render(String name) {
        return render(name, Map.of());
    }

    private static String load(String name) {
        try (var in = new ClassPathResource("prompts/" + name + ".md").getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("缺少提示词模板 " + name, e);
        }
    }
}
