package cn.iocoder.flymo.module.flymoo.service.aigeneration.adapter;

import cn.iocoder.flymo.framework.common.exception.ServiceException;
import cn.iocoder.flymo.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.flymo.module.ai.dal.dataobject.model.AiApiKeyDO;
import cn.iocoder.flymo.module.ai.dal.dataobject.model.AiModelDO;
import cn.iocoder.flymo.module.ai.service.model.AiApiKeyService;
import cn.iocoder.flymo.module.ai.service.model.AiModelService;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenParamsDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationTaskDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.material.MaterialDO;
import cn.iocoder.flymo.module.flymoo.service.material.MaterialService;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.util.List;

import static cn.iocoder.flymo.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.AI_MODEL_NOT_EXISTS;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.AI_SUBMIT_FAILED;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.when;

/**
 * {@link VideoGenerationContextBuilder} 的单元测试：模型/密钥缺失即拒、参考图按入参顺序解析、空值过滤（详设 §5.8）
 */
public class VideoGenerationContextBuilderTest extends BaseMockitoUnitTest {

    private static final Long MODEL_ID = 66L;
    private static final Long KEY_ID = 7L;

    @InjectMocks
    private VideoGenerationContextBuilder builder;

    @Mock
    private AiModelService aiModelService;
    @Mock
    private AiApiKeyService aiApiKeyService;
    @Mock
    private MaterialService materialService;

    private AiGenerationTaskDO task(List<Long> refMaterialIds) {
        AiGenParamsDTO params = new AiGenParamsDTO();
        params.setDurationSeconds(5);
        params.setRatio("16:9");
        return AiGenerationTaskDO.builder()
                .modelId(MODEL_ID).params(params).refMaterialIds(refMaterialIds)
                .promptSnapshot("a dress rotating").build();
    }

    private void mockModel(String model) {
        when(aiModelService.getModel(MODEL_ID)).thenReturn(AiModelDO.builder()
                .id(MODEL_ID).model(model).keyId(KEY_ID).build());
    }

    private void mockKey(String apiKey) {
        when(aiApiKeyService.getApiKey(KEY_ID)).thenReturn(AiApiKeyDO.builder()
                .id(KEY_ID).apiKey(apiKey).url("https://ark.cn-beijing.volces.com/api/v3").build());
    }

    @Test
    public void testBuild_success_mapsAllFields() {
        mockModel("seedance-1-0");
        mockKey("sk-real-key");
        AiGenerationTaskDO task = task(List.of());

        GenerationContext ctx = builder.build(task);

        assertEquals(MODEL_ID, ctx.getModelId());
        assertEquals("seedance-1-0", ctx.getModel());
        assertEquals("sk-real-key", ctx.getApiKey());
        assertEquals("https://ark.cn-beijing.volces.com/api/v3", ctx.getBaseUrl());
        assertSame(task.getParams(), ctx.getParams());
        assertEquals("a dress rotating", ctx.getPromptSnapshot());
        assertTrue(ctx.getRefMedias().isEmpty());
    }

    @Test
    public void testBuild_modelNull_throwsModelNotExists() {
        when(aiModelService.getModel(MODEL_ID)).thenReturn(null);

        assertServiceException(() -> builder.build(task(List.of())), AI_MODEL_NOT_EXISTS);
    }

    @Test
    public void testBuild_modelBlank_throwsModelNotExists() {
        mockModel("  ");

        assertServiceException(() -> builder.build(task(List.of())), AI_MODEL_NOT_EXISTS);
    }

    @Test
    public void testBuild_apiKeyNull_throwsSubmitFailed() {
        mockModel("seedance-1-0");
        when(aiApiKeyService.getApiKey(KEY_ID)).thenReturn(null);

        ServiceException ex = assertThrows(ServiceException.class, () -> builder.build(task(List.of())));
        assertEquals(AI_SUBMIT_FAILED.getCode(), ex.getCode());
    }

    @Test
    public void testBuild_apiKeyBlank_throwsSubmitFailed() {
        mockModel("seedance-1-0");
        mockKey("");

        ServiceException ex = assertThrows(ServiceException.class, () -> builder.build(task(List.of())));
        assertEquals(AI_SUBMIT_FAILED.getCode(), ex.getCode());
    }

    @Test
    public void testBuild_refUrls_preserveInputOrder() {
        mockModel("seedance-1-0");
        mockKey("sk-real-key");
        // 素材服务返回顺序与入参相反，解析必须按 refMaterialIds 顺序：首帧=11，尾帧=12
        when(materialService.getMaterialList(anyCollection())).thenReturn(List.of(
                MaterialDO.builder().id(12L).fileUrl("https://img/last.png").build(),
                MaterialDO.builder().id(11L).fileUrl("https://img/first.png").build()));

        GenerationContext ctx = builder.build(task(List.of(11L, 12L)));

        assertEquals(List.of(new GenerationContext.RefMedia("https://img/first.png", "first_frame"),
                new GenerationContext.RefMedia("https://img/last.png", "last_frame")), ctx.getRefMedias());
    }

    @Test
    public void testBuild_refUrls_filtersBlankAndMissing() {
        mockModel("seedance-1-0");
        mockKey("sk-real-key");
        // 11 有 URL，12 空串被过滤，13 无对应素材被过滤
        when(materialService.getMaterialList(anyCollection())).thenReturn(List.of(
                MaterialDO.builder().id(11L).fileUrl("https://img/first.png").build(),
                MaterialDO.builder().id(12L).fileUrl("  ").build()));

        AiGenerationTaskDO task = task(List.of(11L, 12L, 13L));
        task.getParams().setRefRoles(List.of("first_frame", "last_frame", "reference_image"));

        GenerationContext ctx = builder.build(task);

        assertEquals(List.of(new GenerationContext.RefMedia("https://img/first.png", "first_frame")),
                ctx.getRefMedias());
    }

    @Test
    public void testBuild_nullRefMaterialIds_emptyUrls() {
        mockModel("seedance-1-0");
        mockKey("sk-real-key");

        GenerationContext ctx = builder.build(task(null));

        assertTrue(ctx.getRefMedias().isEmpty());
    }


    @Test
    public void testBuild_explicitRefRoles_preserveRolesAndUrls() {
        mockModel("doubao-seedance-2-5-260628");
        mockKey("sk-real-key");
        AiGenParamsDTO params = new AiGenParamsDTO();
        params.setRatio("adaptive");
        params.setDurationSeconds(5);
        params.setRefRoles(List.of("reference_image", "reference_video"));
        AiGenerationTaskDO task = AiGenerationTaskDO.builder()
                .modelId(MODEL_ID).params(params).refMaterialIds(List.of(11L, 12L))
                .promptSnapshot("dress").build();
        when(materialService.getMaterialList(anyCollection())).thenReturn(List.of(
                MaterialDO.builder().id(11L).fileUrl("https://img/a.png").build(),
                MaterialDO.builder().id(12L).fileUrl("https://vid/b.mp4").build()));

        GenerationContext ctx = builder.build(task);

        assertEquals(List.of(new GenerationContext.RefMedia("https://img/a.png", "reference_image"),
                new GenerationContext.RefMedia("https://vid/b.mp4", "reference_video")), ctx.getRefMedias());
    }

    @Test
    public void testBuild_explicitRefRolesSizeMismatch_throwsSubmitFailed() {
        mockModel("doubao-seedance-2-5-260628");
        mockKey("sk-real-key");
        AiGenParamsDTO params = new AiGenParamsDTO();
        params.setRefRoles(List.of("first_frame"));
        AiGenerationTaskDO task = AiGenerationTaskDO.builder()
                .modelId(MODEL_ID).params(params).refMaterialIds(List.of(11L, 12L))
                .promptSnapshot("dress").build();

        ServiceException ex = assertThrows(ServiceException.class, () -> builder.build(task));
        assertEquals(AI_SUBMIT_FAILED.getCode(), ex.getCode());
    }

    @Test
    public void testBuild_moreThanTwoRefsWithoutRoles_throwsSubmitFailed() {
        mockModel("doubao-seedance-2-5-260628");
        mockKey("sk-real-key");
        AiGenerationTaskDO task = AiGenerationTaskDO.builder()
                .modelId(MODEL_ID).params(new AiGenParamsDTO()).refMaterialIds(List.of(11L, 12L, 13L))
                .promptSnapshot("dress").build();

        ServiceException ex = assertThrows(ServiceException.class, () -> builder.build(task));
        assertEquals(AI_SUBMIT_FAILED.getCode(), ex.getCode());
    }

}
