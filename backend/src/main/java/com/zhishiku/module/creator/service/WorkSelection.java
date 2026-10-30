package com.zhishiku.module.creator.service;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.*;

/** 扫描公开作品后选择最新与获赞最高的两个集合，按作品 ID 合并。 */
public final class WorkSelection {
    private final int latestCount;
    private final int popularCount;
    private final Set<String> seen = new HashSet<>();
    private final NavigableSet<JsonNode> latest = new TreeSet<>(Comparator
            .comparingLong((JsonNode n) -> n.path("create_time").asLong()).thenComparing(n -> n.path("aweme_id").asText()));
    private final NavigableSet<JsonNode> popular = new TreeSet<>(Comparator
            .comparingLong((JsonNode n) -> n.path("statistics").path("digg_count").asLong())
            .thenComparingLong(n -> n.path("create_time").asLong()).thenComparing(n -> n.path("aweme_id").asText()));

    public WorkSelection(int latestCount, int popularCount) {
        this.latestCount = latestCount;
        this.popularCount = popularCount;
    }
    public void accept(JsonNode n) {
        String id = n.path("aweme_id").asText("");
        if (!id.matches("\\d{10,25}") || !seen.add(id)) return;
        latest.add(n);
        if (latest.size() > latestCount) latest.pollFirst();
        popular.add(n);
        if (popular.size() > popularCount) popular.pollFirst();
    }
    public int scanned() { return seen.size(); }
    public List<JsonNode> selected() {
        Map<String, JsonNode> result = new LinkedHashMap<>();
        latest.descendingSet().forEach(n -> result.put(n.path("aweme_id").asText(), n));
        popular.descendingSet().forEach(n -> result.put(n.path("aweme_id").asText(), n));
        return List.copyOf(result.values());
    }
}
