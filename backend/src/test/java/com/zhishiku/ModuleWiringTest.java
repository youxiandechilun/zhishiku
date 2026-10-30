package com.zhishiku;

import com.zhishiku.common.constant.TaskType;
import com.zhishiku.module.dashboard.mapper.DashboardMapper;
import com.zhishiku.module.creation.entity.Creation;
import com.zhishiku.module.creation.mapper.CreationMapper;
import com.zhishiku.module.creation.service.CreationService;
import com.zhishiku.module.creator.entity.Creator;
import com.zhishiku.module.creator.mapper.CreatorMapper;
import com.zhishiku.module.douyin.entity.DouyinAccount;
import com.zhishiku.module.douyin.mapper.DouyinAccountMapper;
import com.zhishiku.module.llm.entity.LlmModel;
import com.zhishiku.module.llm.entity.LlmProvider;
import com.zhishiku.module.llm.mapper.LlmModelMapper;
import com.zhishiku.module.llm.mapper.LlmProviderMapper;
import com.zhishiku.module.setting.entity.SysSetting;
import com.zhishiku.module.setting.mapper.SysSettingMapper;
import com.zhishiku.module.skill.entity.Skill;
import com.zhishiku.module.skill.mapper.SkillMapper;
import com.zhishiku.module.task.entity.Task;
import com.zhishiku.module.task.executor.TaskHandler;
import com.zhishiku.module.task.mapper.TaskMapper;
import com.zhishiku.module.track.entity.Track;
import com.zhishiku.module.track.mapper.TrackMapper;
import com.zhishiku.module.video.entity.Video;
import com.zhishiku.module.video.entity.VideoAnalysis;
import com.zhishiku.module.video.mapper.VideoAnalysisMapper;
import com.zhishiku.module.video.mapper.VideoMapper;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import javax.sql.DataSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class ModuleWiringTest {

    @TempDir
    Path dataDir;

    @Test
    void loadsBusinessModulesWithAllMappersAndOriginalApiRoutes() {
        DataSource dataSource = mock(DataSource.class);
        new WebApplicationContextRunner()
                .withInitializer(new ConfigDataApplicationContextInitializer())
                .withUserConfiguration(ZhishikuApplication.class)
                .withBean(DataSource.class, () -> dataSource)
                .withPropertyValues("app.data-dir=" + dataDir, "spring.sql.init.mode=never")
                .run(context -> {
                    assertThat(context).hasNotFailed().hasSingleBean(CreationService.class);
                    var configuration = context.getBean(SqlSessionFactory.class).getConfiguration();
                    List<Class<?>> mappers = List.of(CreationMapper.class, CreatorMapper.class,
                            DouyinAccountMapper.class, LlmModelMapper.class, LlmProviderMapper.class,
                            SysSettingMapper.class, SkillMapper.class, TaskMapper.class, TrackMapper.class,
                            VideoMapper.class, VideoAnalysisMapper.class, DashboardMapper.class);
                    assertThat(configuration.getMapperRegistry().getMappers())
                            .containsExactlyInAnyOrderElementsOf(mappers);
                    for (Class<?> mapper : mappers) {
                        assertThat(context.getBean(mapper)).isNotNull();
                        for (var method : mapper.getMethods()) {
                            String statement = mapper.getName() + "." + method.getName();
                            assertThat(configuration.hasStatement(statement)).as(statement).isTrue();
                        }
                    }
                    List<Class<?>> entities = List.of(Creation.class, Creator.class, DouyinAccount.class,
                            LlmModel.class, LlmProvider.class, SysSetting.class, Skill.class, Task.class,
                            Track.class, Video.class, VideoAnalysis.class);
                    for (Class<?> entity : entities) {
                        assertThat(configuration.getTypeAliasRegistry().resolveAlias(entity.getSimpleName()))
                                .isEqualTo(entity);
                    }
                    assertThat(context.getBeansOfType(TaskHandler.class).values())
                            .extracting(TaskHandler::type)
                            .containsExactlyInAnyOrder(TaskType.FETCH_CREATOR, TaskType.ANALYZE_VIDEO,
                                    TaskType.DISTILL_SKILL, TaskType.DISTILL_AUTO, TaskType.COMPOSE_SKILL);

                    var handlerMapping = context.getBean(RequestMappingHandlerMapping.class);
                    var routes = handlerMapping.getHandlerMethods().entrySet().stream()
                            .filter(entry -> entry.getValue().getBeanType().getPackageName()
                                    .startsWith("com.zhishiku.module."))
                            .flatMap(entry -> entry.getKey().getMethodsCondition().getMethods().stream()
                                    .flatMap(method -> entry.getKey().getPatternValues().stream()
                                            .map(pattern -> method + " " + pattern)))
                            .toList();
                    try (var reader = new BufferedReader(new InputStreamReader(
                            new ClassPathResource("api-routes.txt").getInputStream(), StandardCharsets.UTF_8))) {
                        var originalRoutes = reader.lines().filter(line -> !line.isBlank()).toList();
                        assertThat(routes).containsExactlyInAnyOrderElementsOf(originalRoutes);
                    }
                    verify(dataSource, never()).getConnection();
                });
    }
}
