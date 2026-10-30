package com.zhishiku.module.creator.service;
import com.zhishiku.common.media.MediaStore;
import com.zhishiku.module.creation.mapper.CreationMapper;
import com.zhishiku.module.creator.mapper.CreatorMapper;
import com.zhishiku.module.creator.service.impl.CreatorServiceImpl;
import com.zhishiku.module.douyin.client.DouyinHttp;
import com.zhishiku.module.setting.service.SettingService;
import com.zhishiku.module.skill.mapper.SkillMapper;
import com.zhishiku.module.task.mapper.TaskMapper;
import com.zhishiku.module.task.service.TaskService;
import com.zhishiku.module.track.mapper.TrackMapper;
import com.zhishiku.module.video.mapper.*;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.mockito.Mockito.*;
class CreatorDeletionLineageTest {
    @Test void deletingAnAuthorClearsLiveVideoLinksButKeepsIndependentDerivedSkillsAndTheirSnapshots() {
        CreatorMapper creators=mock(CreatorMapper.class);VideoMapper videos=mock(VideoMapper.class);SkillMapper skills=mock(SkillMapper.class);
        CreatorServiceImpl service=new CreatorServiceImpl(creators,mock(TrackMapper.class),videos,mock(VideoAnalysisMapper.class),skills,
                mock(CreationMapper.class),mock(TaskMapper.class),mock(TaskService.class),mock(SettingService.class),mock(DouyinHttp.class),mock(MediaStore.class),
                mock(com.zhishiku.module.knowledge.service.KnowledgeVaultService.class));
        when(skills.selectIdsByCreatorIds(List.of(1L))).thenReturn(List.of(10L));
        when(videos.selectAwemeIdsByCreatorIds(List.of(1L))).thenReturn(List.of());
        when(videos.selectIdsByCreator(1L,null)).thenReturn(List.of(3L,4L));
        service.delete(List.of(1L));
        verify(skills).deleteSkillVideosByVideoIds(List.of(3L,4L));
        verify(skills).deleteByIds(List.of(10L));
        verify(skills).deleteSourcesBySkillIds(List.of(10L));
        verify(skills,never()).deleteByIds(List.of(50L));
    }
}
