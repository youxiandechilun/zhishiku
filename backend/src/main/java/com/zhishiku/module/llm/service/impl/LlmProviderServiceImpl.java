package com.zhishiku.module.llm.service.impl;

import com.zhishiku.common.exception.BizException;
import com.zhishiku.common.result.PageResult;
import com.zhishiku.module.llm.client.LlmClient;
import com.zhishiku.module.llm.client.LlmConnection;
import com.zhishiku.module.llm.client.LlmException;
import com.zhishiku.module.llm.client.RemoteModel;
import com.zhishiku.module.llm.dto.ProviderDTO;
import com.zhishiku.module.llm.dto.ProviderQuery;
import com.zhishiku.module.llm.entity.LlmModel;
import com.zhishiku.module.llm.entity.LlmProvider;
import com.zhishiku.module.llm.mapper.LlmModelMapper;
import com.zhishiku.module.llm.mapper.LlmProviderMapper;
import com.zhishiku.module.llm.service.LlmProviderService;
import com.zhishiku.module.llm.vo.ProviderVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

@Slf4j
@Service
@RequiredArgsConstructor
public class LlmProviderServiceImpl implements LlmProviderService {

    /** 根据模型名粗略判断是否带视觉能力，用户可在能力配置里修改 */
    private static final Pattern VISION_HINT = Pattern.compile(
            "gpt-4o|gpt-4\\.1|gpt-[5-9]|o[34]|claude|gemini|vl|vision|-4v|omni|seed|kimi-k2|grok-4|llava|pixtral",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern AUDIO_HINT = Pattern.compile("audio|omni|gemini", Pattern.CASE_INSENSITIVE);
    private static final Pattern NON_CHAT = Pattern.compile(
            "embedding|embed|tts|whisper|dall-e|image-|moderation|rerank|transcribe|realtime",
            Pattern.CASE_INSENSITIVE);

    private final LlmProviderMapper providerMapper;
    private final LlmModelMapper modelMapper;
    private final LlmClient llmClient;

    @Override
    public PageResult<ProviderVO> page(ProviderQuery query) {
        PageResult<ProviderVO> page = PageResult.of(() -> providerMapper.count(query),
                () -> providerMapper.selectPage(query));
        page.getRows().forEach(p -> p.setApiKey(mask(p.getApiKey())));
        return page;
    }

    @Override
    public int add(ProviderDTO dto) {
        BizException.isTrue(dto.getApiKey() != null && !dto.getApiKey().isBlank(), "请填写密钥");
        LlmProvider p = toEntity(dto);
        providerMapper.insert(p);
        try {
            return syncModels(p.getId());
        } catch (BizException e) {
            // 供应商已保存，拉取失败时提示用户稍后重试
            throw new BizException("供应商已保存，但获取模型列表失败：" + e.getMessage());
        }
    }

    @Override
    public void update(ProviderDTO dto) {
        BizException.isTrue(dto.getId() != null && providerMapper.selectById(dto.getId()) != null, "供应商不存在");
        providerMapper.update(toEntity(dto));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(List<Long> ids) {
        modelMapper.deleteByProviderIds(ids);
        providerMapper.deleteByIds(ids);
    }

    @Override
    public int syncModels(Long providerId) {
        LlmProvider p = BizException.notNull(providerMapper.selectById(providerId), "供应商不存在");
        LlmConnection conn = new LlmConnection(p.getProtocol(), p.getBaseUrl(), p.getApiKey(), "", 0, 0);
        List<RemoteModel> remote;
        try {
            List<String> specified = com.zhishiku.common.util.JsonUtils.toStringList(p.getModelFilter());
            remote = specified.isEmpty() ? llmClient.listModels(conn)
                    : specified.stream().map(id -> new RemoteModel(id, id, null)).toList();
        } catch (LlmException e) {
            throw new BizException(e.getMessage());
        }
        BizException.isTrue(!remote.isEmpty(), "该供应商没有返回任何模型");
        int added = 0;
        for (RemoteModel r : remote) {
            com.zhishiku.common.util.TextLimits.identifier(r.id(), com.zhishiku.common.util.TextLimits.MODEL_ID_CHARS, "模型标识");
            if (NON_CHAT.matcher(r.id()).find()) {
                continue;
            }
            try {
                added += modelMapper.insert(guess(providerId, r));
            } catch (org.springframework.dao.DuplicateKeyException ignored) {
                // 同供应商重复同步不新增；其他数据错误必须继续上报。
            }
        }
        return added;
    }

    private LlmModel guess(Long providerId, RemoteModel r) {
        String id = r.id().toLowerCase(Locale.ROOT);
        LlmModel m = new LlmModel();
        m.setProviderId(providerId);
        m.setModelId(r.id());
        m.setDisplayName(Objects.equals(r.name(), r.id()) ? "" : r.name());
        m.setSupportsVision(VISION_HINT.matcher(id).find());
        m.setSupportsAudio(AUDIO_HINT.matcher(id).find());
        int ctx = r.contextLength() != null && r.contextLength() > 0 ? r.contextLength()
                : id.contains("gemini") ? 1_000_000 : id.contains("claude") ? 200_000 : 128_000;
        m.setContextLength(ctx);
        m.setMaxOutputTokens(16_000);
        m.setMaxImages(id.contains("claude") ? 100 : 50);
        m.setTemperature(0.7);
        return m;
    }

    private LlmProvider toEntity(ProviderDTO dto) {
        LlmProvider p = new LlmProvider();
        p.setId(dto.getId());
        p.setName(dto.getName().trim());
        p.setProtocol(dto.getProtocol());
        p.setBaseUrl(dto.getBaseUrl().trim());
        p.setApiKey(dto.getApiKey() == null ? null : dto.getApiKey().trim());
        p.setRemark(Objects.requireNonNullElse(dto.getRemark(), ""));
        if (dto.getModelIds() != null) p.setModelFilter(com.zhishiku.common.util.JsonUtils.toJson(
                dto.getModelIds().stream().map(String::strip).filter(s -> !s.isEmpty()).distinct().toList()));
        return p;
    }

    static String mask(String key) {
        if (key == null || key.length() <= 8) {
            return "********";
        }
        return key.substring(0, 4) + "********" + key.substring(key.length() - 4);
    }
}
