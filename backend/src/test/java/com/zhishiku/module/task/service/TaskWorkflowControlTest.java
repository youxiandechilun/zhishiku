package com.zhishiku.module.task.service;
import com.zhishiku.common.constant.*;
import com.zhishiku.common.util.JsonUtils;
import com.zhishiku.module.task.entity.Task;
import com.zhishiku.module.task.executor.TaskDispatcher;
import com.zhishiku.module.task.mapper.TaskMapper;
import com.zhishiku.module.task.service.impl.TaskServiceImpl;
import com.zhishiku.module.video.mapper.VideoMapper;
import com.zhishiku.module.creator.mapper.CreatorMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import java.util.List;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
class TaskWorkflowControlTest {
    final TaskMapper tasks=mock(TaskMapper.class);
    final VideoMapper videos=mock(VideoMapper.class);
    final CreatorMapper creators=mock(CreatorMapper.class);
    final TaskDispatcher dispatcher=mock(TaskDispatcher.class);
    final TaskServiceImpl service=new TaskServiceImpl(tasks,videos,creators,dispatcher);
    Task parent(String status) { Task t=new Task();t.setId(100L);t.setType(TaskType.COMPOSE_SKILL);t.setStatus(status);
        t.setPayload("{\"resolvedVideoIds\":[3],\"ownedTaskIds\":[201],\"analysisPrepared\":true,\"analysisDependencies\":[{\"videoId\":3,\"taskId\":202}]}");return t; }
    @Test void cancelStopsOnlyOwnedChildrenAndLeavesReusedAnalysisAlone() {
        when(tasks.lockById(100L)).thenReturn(parent(Status.RUNNING));when(tasks.cancel(List.of(100L,201L))).thenReturn(2);
        service.cancel(List.of(100L));verify(dispatcher).interrupt(List.of(100L,201L));
        verify(creators).resetStaleFetchStatus();
        verify(tasks,never()).cancel(List.of(202L));
    }
    @Test void retryKeepsFrozenVideoIdsAndRebuildsFailedDependencies() {
        when(tasks.selectByIds(List.of(100L))).thenReturn(List.of(parent(Status.FAILED)));
        service.retry(List.of(100L));ArgumentCaptor<String> payload=ArgumentCaptor.forClass(String.class);
        verify(tasks).updatePayload(eq(100L),payload.capture());var state=JsonUtils.parse(payload.getValue());
        assertThat(state.path("resolvedVideoIds").get(0).asLong()).isEqualTo(3L);
        assertThat(state.has("analysisPrepared")).isFalse();assertThat(state.has("analysisDependencies")).isFalse();
        verify(tasks).resetToPending(List.of(100L));
    }
}
