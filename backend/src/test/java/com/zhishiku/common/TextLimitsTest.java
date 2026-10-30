package com.zhishiku.common;

import com.zhishiku.common.exception.BizException;
import com.zhishiku.common.util.TextLimits;
import com.zhishiku.common.util.TitleUtils;
import com.zhishiku.module.creation.dto.CreateDTO;
import com.zhishiku.module.skill.dto.SkillEditDTO;
import com.zhishiku.module.track.dto.TrackDTO;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.*;

class TextLimitsTest {
    @Test void labelLimitsNeverLeaveHalfOfASurrogatePair() {
        assertThat(TextLimits.label("名".repeat(127)+"📹",128)).isEqualTo("名".repeat(127));
        assertThat(TextLimits.label("名".repeat(126)+"📹",128)).endsWith("📹");
        assertThat(TitleUtils.shortTitle("名".repeat(23)+"📹")).isEqualTo("名".repeat(23)+"…");
    }

    @Test void identifierLengthUsesDatabaseCharactersAndNeverRewritesTheIdentifier() {
        String id="📹".repeat(512);
        assertThat(TextLimits.identifier(id,512,"模型标识")).isEqualTo(id);
        assertThatThrownBy(()->TextLimits.identifier(id+"x",512,"模型标识")).isInstanceOf(BizException.class).hasMessageContaining("512");
    }

    @Test void boundedBusinessInputsRejectOverflowAndLongSkillDescriptionsRemainEditable() {
        try (var factory=Validation.buildDefaultValidatorFactory()) {
            var validator=factory.getValidator();
            TrackDTO track=new TrackDTO(); track.setName("名".repeat(65)); track.setColor("x".repeat(17));
            assertThat(validator.validate(track)).extracting(v->v.getPropertyPath().toString()).contains("name","color");
            CreateDTO creation=new CreateDTO(); creation.setSkillId(1L); creation.setTopic("题".repeat(501)); creation.setRequirement("求".repeat(2001));
            assertThat(validator.validate(creation)).extracting(v->v.getPropertyPath().toString()).contains("topic","requirement");
            SkillEditDTO skill=new SkillEditDTO(); skill.setId(1L); skill.setName("有效名称"); skill.setContent("正文");
            skill.setDescription("长简介📹".repeat(1000)); skill.setTags(List.of("标签".repeat(1000)));
            assertThat(validator.validate(skill)).isEmpty();
        }
    }
}
