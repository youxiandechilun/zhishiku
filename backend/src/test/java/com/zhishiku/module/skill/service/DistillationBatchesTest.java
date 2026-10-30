package com.zhishiku.module.skill.service;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.assertj.core.api.Assertions.assertThat;
class DistillationBatchesTest {
    @Test void preservesTailAndMiddleDirectionsInsteadOfTruncatingReportsAtTheirBeginning() {
        String body="开头钩子\n"+"甲".repeat(1800)+"\n中间拍摄方法\n"+"乙".repeat(1800)+"\n结尾互动方法";
        var batches=DistillationBatches.pack(List.of(new DistillationBatches.Material("[V3]",body)),1200);
        assertThat(batches).hasSizeGreaterThan(1).allMatch(s->s.length()<=1200);
        String joined=String.join("",batches);
        assertThat(joined).contains("开头钩子","中间拍摄方法","结尾互动方法");
        assertThat(joined.chars().filter(c->c=='甲').count()).isEqualTo(1800);
        assertThat(joined.chars().filter(c->c=='乙').count()).isEqualTo(1800);
    }
    @Test void packsEverySourceAndRetainsItsIdForEvidence() {
        var batches=DistillationBatches.pack(List.of(new DistillationBatches.Material("[S1]","甲".repeat(800)),
                new DistillationBatches.Material("[S2]","乙".repeat(800))),1000);
        assertThat(batches).hasSize(2);assertThat(batches.get(0)).contains("[S1]");assertThat(batches.get(1)).contains("[S2]");
    }
}
