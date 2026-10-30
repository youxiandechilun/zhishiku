package com.zhishiku.module.skill.service;

import com.zhishiku.common.exception.BizException;
import com.zhishiku.module.creator.entity.Creator;
import com.zhishiku.module.creator.mapper.CreatorMapper;
import com.zhishiku.module.llm.service.LlmModelService;
import com.zhishiku.module.setting.dto.SettingsDTO;
import com.zhishiku.module.setting.service.SettingService;
import com.zhishiku.module.skill.dto.ComposeSkillDTO;
import com.zhishiku.module.skill.mapper.SkillMapper;
import com.zhishiku.module.skill.vo.SkillVO;
import com.zhishiku.module.task.service.TaskService;
import com.zhishiku.module.track.entity.Track;
import com.zhishiku.module.track.mapper.TrackMapper;
import com.zhishiku.module.video.entity.Video;
import com.zhishiku.module.video.mapper.*;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class SkillCompositionServiceTest {
    final SkillMapper skills=mock(SkillMapper.class);
    final VideoMapper videos=mock(VideoMapper.class);
    final VideoAnalysisMapper analyses=mock(VideoAnalysisMapper.class);
    final CreatorMapper creators=mock(CreatorMapper.class);
    final TrackMapper tracks=mock(TrackMapper.class);
    final TaskService tasks=mock(TaskService.class);
    final LlmModelService models=mock(LlmModelService.class);
    final SettingService settings=mock(SettingService.class);
    final SkillCompositionService service=new SkillCompositionService(skills,videos,analyses,creators,tracks,tasks,models,settings);
    Creator creator() { Creator c=new Creator();c.setId(1L);c.setNickname("甲博主");c.setTrackId(8L);when(creators.selectById(1L)).thenReturn(c);return c; }
    SkillVO source(long id,long owner,long track) { SkillVO s=new SkillVO();s.setId(id);s.setCreatorId(owner);s.setTrackId(track);s.setName("来源"+id);when(skills.selectVOById(id)).thenReturn(s);return s; }
    @Test void latestThirtyMeansLatestPublishedNotOnlyTheAnalyzedSubset() {
        creator();ComposeSkillDTO dto=new ComposeSkillDTO();dto.setCreatorId(1L);
        when(videos.selectRecentByCreator(1L,30,false)).thenReturn(List.of());
        var plan=service.plan(dto);
        verify(videos).selectRecentByCreator(1L,30,false);
        assertThat(plan.directions()).hasSize(8);
        dto.setVideoScope("analyzed");when(videos.selectRecentByCreator(1L,30,true)).thenReturn(List.of());
        service.plan(dto);verify(videos).selectRecentByCreator(1L,30,true);
    }
    @Test void mergesSameTrackCreatorsAndFreezesTheSelectedSourcesOnSubmit() {
        Track track=new Track();track.setId(8L);track.setName("知识口播");when(tracks.selectById(8L)).thenReturn(track);
        source(1,1,8);source(2,2,8);
        when(skills.selectIdsByTrack(8L)).thenReturn(List.of(1L,2L));
        ComposeSkillDTO dto=new ComposeSkillDTO();dto.setScope("track");dto.setTrackId(8L);dto.setIncludeTrackSkills(true);dto.setSkillIds(List.of(1L));
        when(tasks.submit(anyString(),anyString(),isNull(),isNull(),any())).thenReturn(99L);
        assertThat(service.submit(dto)).isEqualTo(99L);
        assertThat(dto.getSkillIds()).containsExactly(1L,2L);
        assertThat(dto.getIncludeTrackSkills()).isFalse();
        assertThat(dto.getDirections()).hasSize(8);
    }
    @Test void freelyCombinesScopesAndTracksWithoutAssigningItToOneCreator() {
        SkillVO a=source(1,1,8);a.setScope("creator");SkillVO b=source(2,2,9);b.setScope("track");b.setCreatorId(null);
        ComposeSkillDTO dto=new ComposeSkillDTO();dto.setScope("fusion");dto.setSkillIds(List.of(1L,2L,1L));
        var plan=service.plan(dto);assertThat(plan.skills()).containsExactly(a,b);
        assertThat(plan.targetName()).isEqualTo("自由融合");
    }
    @Test void rejectsMislabelingCrossTrackSourcesAsOneTrack() {
        Track track=new Track();track.setName("赛道甲");when(tracks.selectById(8L)).thenReturn(track);source(1,1,9);
        ComposeSkillDTO dto=new ComposeSkillDTO();dto.setScope("track");dto.setTrackId(8L);dto.setSkillIds(List.of(1L));
        assertThatThrownBy(()->service.plan(dto)).isInstanceOf(BizException.class).hasMessageContaining("跨赛道请选自由融合");
    }
    @Test void rejectsSelectedVideosFromOtherAuthorsOrDeletedSources() {
        creator();Video v=new Video();v.setId(3L);v.setCreatorId(2L);when(videos.selectByIds(List.of(3L))).thenReturn(List.of(v));
        ComposeSkillDTO dto=new ComposeSkillDTO();dto.setCreatorId(1L);dto.setVideoScope("selected");dto.setVideoIds(List.of(3L));
        assertThatThrownBy(()->service.plan(dto)).hasMessageContaining("只能使用该博主");
        when(videos.selectByIds(List.of(3L))).thenReturn(List.of());
        assertThatThrownBy(()->service.plan(dto)).hasMessageContaining("已被删除");
    }
    @Test void validatesMultipleCustomDirectionsAndDoesNotRequireAnAnalysisForSkillOnlyComposition() {
        source(1,1,8);ComposeSkillDTO dto=new ComposeSkillDTO();dto.setScope("fusion");dto.setSkillIds(List.of(1L));
        dto.setDirections(List.of("钩子"," 镜头设计 ","钩子"));
        when(settings.get()).thenReturn(new SettingsDTO());
        var preview=service.preview(dto);assertThat(preview.get("directions")).isEqualTo(List.of("钩子","镜头设计"));
        assertThat(preview.get("needsAnalysis")).isEqualTo(0L);
        verifyNoInteractions(analyses);
    }
}
