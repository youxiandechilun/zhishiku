package com.zhishiku.module.creator.service;
import com.fasterxml.jackson.databind.JsonNode;
import com.zhishiku.common.util.JsonUtils;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
class WorkSelectionTest {
    private JsonNode work(int id, long published, long likes) {
        var n = JsonUtils.newObject().put("aweme_id", "76967960912579974" + id).put("create_time", published);
        n.putObject("statistics").put("digg_count", likes);
        return n;
    }
    @Test void selectsOldViralPostsAndIgnoresPinnedOrderingAndDuplicates() {
        WorkSelection selection = new WorkSelection(2, 2);
        var oldViral = work(1, 1, 1000);
        var latestViral = work(2, 100, 900);
        var latest = work(3, 99, 1);
        selection.accept(oldViral); // 置顶作品先出现
        selection.accept(latestViral);
        selection.accept(latest);
        selection.accept(work(4, 50, 30));
        selection.accept(oldViral); // 跨页重复
        assertThat(selection.scanned()).isEqualTo(4);
        assertThat(selection.selected()).containsExactly(latestViral, latest, oldViral);
    }
    @Test void returnsAllAvailableWhenCreatorHasFewerPostsThanRequested() {
        WorkSelection selection = new WorkSelection(30, 30);
        selection.accept(work(1, 20, 1));
        selection.accept(work(2, 10, 100));
        assertThat(selection.selected()).hasSize(2);
    }
    @Test void allowsDisablingPopularSelectionAndIgnoresMissingIds() {
        WorkSelection selection = new WorkSelection(1, 0);
        var newest = work(1, 20, 1);
        selection.accept(newest);
        selection.accept(work(2, 10, 100));
        selection.accept(JsonUtils.newObject());
        assertThat(selection.selected()).containsExactly(newest);
    }
}
