package cn.iocoder.flymo.module.flymoo.service.aigeneration.adapter;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.flymo.module.ai.dal.dataobject.model.AiApiKeyDO;
import cn.iocoder.flymo.module.ai.dal.dataobject.model.AiModelDO;
import cn.iocoder.flymo.module.ai.service.model.AiApiKeyService;
import cn.iocoder.flymo.module.ai.service.model.AiModelService;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenParamsDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationTaskDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.material.MaterialDO;
import cn.iocoder.flymo.module.flymoo.service.material.MaterialService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static cn.iocoder.flymo.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.flymo.framework.common.exception.util.ServiceExceptionUtil.exception0;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.AI_MODEL_NOT_EXISTS;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.AI_SUBMIT_FAILED;

/**
 * 视频提交/查询上下文装配（详设 §5.8）：model 取 ai_model.model，apiKey/url 取 ai_api_key（经 key_id），
 * 参考素材 URL 由 refMaterialIds 经 MaterialService 解析（保持入参顺序），角色取请求 refRoles，
 * 缺省按位置回退（1=首帧、2=首尾帧）。<b>密钥禁止落日志</b>。
 */
@Component
public class VideoGenerationContextBuilder {

    @Resource
    private AiModelService aiModelService;

    @Resource
    private AiApiKeyService aiApiKeyService;

    @Resource
    private MaterialService materialService;

    public GenerationContext build(AiGenerationTaskDO task) {
        AiModelDO model = aiModelService.getModel(task.getModelId());
        if (model == null || StrUtil.isBlank(model.getModel())) {
            throw exception(AI_MODEL_NOT_EXISTS);
        }
        AiApiKeyDO key = aiApiKeyService.getApiKey(model.getKeyId());
        if (key == null || StrUtil.isBlank(key.getApiKey())) {
            throw exception0(AI_SUBMIT_FAILED.getCode(), "视频模型密钥未配置");
        }
        return GenerationContext.builder()
                .modelId(model.getId())
                .model(model.getModel())
                .apiKey(key.getApiKey())
                .baseUrl(key.getUrl())
                .params(task.getParams())
                .refMedias(resolveRefMedias(task))
                .promptSnapshot(task.getPromptSnapshot())
                .build();
    }

    private List<GenerationContext.RefMedia> resolveRefMedias(AiGenerationTaskDO task) {
        List<Long> refMaterialIds = task.getRefMaterialIds();
        if (CollUtil.isEmpty(refMaterialIds)) {
            return List.of();
        }
        List<String> roles = resolveRoles(task.getParams(), refMaterialIds.size());
        Map<Long, String> urlById = materialService.getMaterialList(refMaterialIds).stream()
                .filter(material -> material.getId() != null)
                .collect(Collectors.toMap(MaterialDO::getId, MaterialDO::getFileUrl, (a, b) -> a, java.util.HashMap::new));
        List<GenerationContext.RefMedia> medias = new ArrayList<>();
        for (int i = 0; i < refMaterialIds.size(); i++) {
            String url = urlById.get(refMaterialIds.get(i));
            if (StrUtil.isNotBlank(url)) {
                medias.add(new GenerationContext.RefMedia(url, roles.get(i)));
            }
        }
        return medias;
    }

    private List<String> resolveRoles(AiGenParamsDTO params, int refCount) {
        List<String> explicit = params == null ? null : params.getRefRoles();
        if (explicit != null) {
            if (explicit.size() != refCount) {
                throw exception0(AI_SUBMIT_FAILED.getCode(), "参考素材角色与素材数量不一致");
            }
            return explicit;
        }
        if (refCount > 2) {
            throw exception0(AI_SUBMIT_FAILED.getCode(), "多参考素材缺少角色声明");
        }
        if (refCount == 1) {
            return List.of("first_frame");
        }
        if (refCount == 2) {
            return List.of("first_frame", "last_frame");
        }
        return List.of();
    }

}
