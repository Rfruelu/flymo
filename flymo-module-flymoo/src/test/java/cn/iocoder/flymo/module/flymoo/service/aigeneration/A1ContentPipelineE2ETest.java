package cn.iocoder.flymo.module.flymoo.service.aigeneration;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import cn.iocoder.flymo.framework.common.util.json.JsonUtils;
import cn.iocoder.flymo.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.flymo.module.ai.dal.dataobject.model.AiModelDO;
import cn.iocoder.flymo.module.ai.enums.model.AiModelTypeEnum;
import cn.iocoder.flymo.module.ai.enums.model.AiPlatformEnum;
import cn.iocoder.flymo.module.ai.service.model.AiModelService;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenParamsDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationCallRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationCandidateRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationPlanCallSummaryRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationPlanCreateReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationPlanItemReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationPlanItemRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationPlanMatrixDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationPlanRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.nodeoutput.vo.NodeOutputResolveReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.nodeoutput.vo.NodeOutputResolveRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.prompt.vo.PromptAssistReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.prompt.vo.PromptAssistRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.prompt.vo.PromptSaveReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.prompt.vo.PromptVariableDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationCallDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationPlanDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationPlanItemDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationTaskDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.material.MaterialDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.prompt.PromptCategoryDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.prompt.PromptDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.task.LaunchNodeOutputDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.task.LaunchTaskRecordDO;
import cn.iocoder.flymo.module.flymoo.dal.mysql.aigeneration.AiGenerationCallMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.aigeneration.AiGenerationPlanItemMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.aigeneration.AiGenerationPlanMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.aigeneration.AiGenerationTaskMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.material.MaterialMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.prompt.PromptCategoryMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.prompt.PromptMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.task.LaunchNodeOutputMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.task.LaunchTaskRecordMapper;
import cn.iocoder.flymo.module.flymoo.enums.AiCandidateSourceEnum;
import cn.iocoder.flymo.module.flymoo.enums.AiGenTypeEnum;
import cn.iocoder.flymo.module.flymoo.enums.AiGenerationStatusEnum;
import cn.iocoder.flymo.module.flymoo.enums.MaterialTypeEnum;
import cn.iocoder.flymo.module.flymoo.framework.config.FlymooProperties;
import cn.iocoder.flymo.module.flymoo.service.aigeneration.adapter.VideoGenerationAdapterRouter;
import cn.iocoder.flymo.module.flymoo.service.aigeneration.adapter.VideoGenerationContextBuilder;
import cn.iocoder.flymo.module.flymoo.service.aigeneration.capability.ModelCapabilityMatrix;
import cn.iocoder.flymo.module.flymoo.service.aigeneration.capability.ModelCapabilityValidator;
import cn.iocoder.flymo.module.flymoo.service.material.MaterialService;
import cn.iocoder.flymo.module.flymoo.service.nodeoutput.LaunchNodeOutputServiceImpl;
import cn.iocoder.flymo.module.flymoo.service.prompt.PromptAssistService;
import cn.iocoder.flymo.module.flymoo.service.prompt.PromptAssistServiceImpl;
import cn.iocoder.flymo.module.flymoo.service.prompt.PromptServiceImpl;
import cn.iocoder.flymo.module.flymoo.service.task.LaunchRequirementServiceImpl;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.transaction.TransactionAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static cn.iocoder.flymo.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.AI_PLAN_SECONDARY_APPROVAL_REQUIRED;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.AI_PLAN_QUOTA_EXCEEDED;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * 工单 038：A1 内容流水线端到端验收（H2 真实服务 + mock Provider / stub ChatModel，零真实付费请求）。
 */
@Import({AiGenerationServiceImpl.class, AiGenerationPlanServiceImpl.class, AiGenerationCallServiceImpl.class,
        AiGenerationCandidateServiceImpl.class, PromptServiceImpl.class, PromptAssistServiceImpl.class,
        LaunchRequirementServiceImpl.class, LaunchNodeOutputServiceImpl.class, AiImageSizeCalculator.class,
        FlymooProperties.class, ModelCapabilityMatrix.class, ModelCapabilityValidator.class})
@ImportAutoConfiguration(TransactionAutoConfiguration.class)
public class A1ContentPipelineE2ETest extends BaseDbUnitTest {

    private static final Long PROCESS_ID = 100L;
    private static final Long CHAT_MODEL_ID = 88L;
    private static final Long IMAGE_MODEL_ID = 66L;
    private static final Long EDIT_MODEL_ID = 67L;
    private static final String TEMPLATE_CODE = "E2E_MAIN_IMAGE";
    private static final String SECRET = "sk-e2e-provider-secret-1234567890";
    private static final String ASSIST_JSON = "{\"subject\":\"白色连衣裙\",\"color\":\"米白\",\"fabric\":\"棉麻\","
            + "\"scene\":\"海边\",\"light\":\"自然侧逆光\",\"composition\":\"全身居中\",\"action\":\"转身微笑\","
            + "\"negativePrompt\":\"模糊, 畸形\",\"prompt\":\"白色棉麻连衣裙，海边自然侧逆光，全身居中，转身微笑\"}";

    @Resource
    private AiGenerationServiceImpl aiGenerationService;

    @Resource
    private AiGenerationPlanServiceImpl planService;

    @Resource
    private AiGenerationCallServiceImpl callService;

    @Resource
    private AiGenerationCandidateServiceImpl candidateService;

    @Resource
    private PromptServiceImpl promptService;

    @Resource
    private PromptAssistService promptAssistService;

    @Resource
    private LaunchNodeOutputServiceImpl nodeOutputService;

    @Resource
    private AiGenerationTaskMapper taskMapper;

    @Resource
    private AiGenerationCallMapper callMapper;

    @Resource
    private AiGenerationPlanMapper planMapper;

    @Resource
    private AiGenerationPlanItemMapper planItemMapper;

    @Resource
    private PromptMapper promptMapper;

    @Resource
    private PromptCategoryMapper promptCategoryMapper;

    @Resource
    private MaterialMapper materialMapper;

    @Resource
    private LaunchTaskRecordMapper recordMapper;

    @Resource
    private LaunchNodeOutputMapper nodeOutputMapper;

    @Resource
    private FlymooProperties properties;

    @MockitoBean
    private AiModelService aiModelService;

    @MockitoBean
    private AiImageGenerationExecutor imageExecutor;

    @MockitoBean
    private AiVideoGenerationExecutor videoExecutor;

    @MockitoBean
    private VideoGenerationAdapterRouter adapterRouter;

    @MockitoBean
    private VideoGenerationContextBuilder contextBuilder;

    @MockitoBean
    private AiGenerationResultService resultService;

    @MockitoBean
    private RedissonClient redissonClient;

    @MockitoBean
    private MaterialService materialService;

    private ChatModel chatModel;

    @BeforeEach
    public void setUp() {
        FlymooProperties.Upscale upscale = properties.getAi().getUpscale();
        upscale.setEnabled(true);
        upscale.setModelId(null);
        upscale.setMaxFactor(4);
        properties.getAi().getImage().setMaxSide(1440);
        properties.getAi().getImage().setTierLongEdge(Map.of("1K", 1024, "2K", 1440, "4K", 3840));

        chatModel = mock(ChatModel.class);
        AiModelDO chatModelDO = AiModelDO.builder().id(CHAT_MODEL_ID).name("qwen-plus").model("qwen-plus")
                .platform(AiPlatformEnum.TONG_YI.getPlatform()).type(AiModelTypeEnum.CHAT.getType()).status(0).build();
        AiModelDO imageModel = AiModelDO.builder().id(IMAGE_MODEL_ID).name("wanx-t2i").model("wanx2.1-t2i-plus")
                .platform(AiPlatformEnum.TONG_YI.getPlatform()).type(AiModelTypeEnum.IMAGE.getType()).status(0).build();
        AiModelDO editModel = AiModelDO.builder().id(EDIT_MODEL_ID).name("wanx-edit").model("wanx2.1-imageedit")
                .platform(AiPlatformEnum.TONG_YI.getPlatform()).type(AiModelTypeEnum.IMAGE.getType()).status(0).build();
        lenient().when(aiModelService.getRequiredDefaultModel(AiModelTypeEnum.CHAT.getType()))
                .thenReturn(chatModelDO);
        lenient().when(aiModelService.getChatModel(CHAT_MODEL_ID)).thenReturn(chatModel);
        lenient().when(aiModelService.getModel(anyLong())).thenAnswer(invocation -> {
            Long id = invocation.getArgument(0);
            if (IMAGE_MODEL_ID.equals(id)) {
                return imageModel;
            }
            if (EDIT_MODEL_ID.equals(id)) {
                return editModel;
            }
            return null;
        });

        RLock lock = mock(RLock.class);
        lenient().when(redissonClient.getLock(anyString())).thenReturn(lock);
        lenient().when(lock.isHeldByCurrentThread()).thenReturn(true);
        lenient().when(materialService.getMaterialList(anyList())).thenAnswer(invocation -> {
            List<Long> ids = invocation.getArgument(0);
            List<MaterialDO> result = new ArrayList<>();
            for (Long id : ids) {
                MaterialDO material = materialMapper.selectById(id);
                if (material != null) {
                    result.add(material);
                }
            }
            return result;
        });
    }

    private PromptAssistRespDTO stubAssistSuccess() {
        ChatResponse response = new ChatResponse(List.of(new Generation(new AssistantMessage(ASSIST_JSON))));
        when(chatModel.call(any(Prompt.class))).thenReturn(response);
        PromptAssistReqDTO req = new PromptAssistReqDTO();
        req.setRequestId("e2e-assist-1");
        req.setRequirement("海边白裙，棉麻面料，动作转身微笑");
        req.setOriginalPrompt("白裙");
        return promptAssistService.assist(req);
    }

    private Long insertPromptTemplate(PromptAssistRespDTO assist) {
        PromptCategoryDO category = PromptCategoryDO.builder().name("图片生成").description("").build();
        promptCategoryMapper.insert(category);
        PromptSaveReqDTO req = new PromptSaveReqDTO();
        req.setCategoryId(category.getId());
        req.setTemplateCode(TEMPLATE_CODE);
        req.setName("E2E 主图提示词");
        req.setSystemPrompt("电商服装主图，人物{{persona_role}}，场景{{scene}}");
        req.setUserPrompt(assist.getPrompt() + "，动作{{action}}，构图{{composition}}，颜色{{color_list}}");
        req.setNegativePrompt("模糊, 畸形");
        req.setVariables(List.of(
                PromptVariableDTO.builder().name("persona_role").label("人物定位").required(true).build(),
                PromptVariableDTO.builder().name("scene").label("场景").required(true).build(),
                PromptVariableDTO.builder().name("action").label("动作").required(true).build(),
                PromptVariableDTO.builder().name("composition").label("构图").required(true).build(),
                PromptVariableDTO.builder().name("color_list").label("颜色清单").required(true).build()));
        return promptService.savePrompt(req);
    }

    private void insertRequirementSheet() {
        recordMapper.insert(LaunchTaskRecordDO.builder()
                .processId(PROCESS_ID).nodeCode("STYLING_PLAN_OUTPUT").taskId("task-req-1")
                .formData(Map.of(
                        "personaRole", "25岁女性",
                        "sceneDesc", "纯白影棚",
                        "actionDesc", "侧身回眸",
                        "colorList", "红色、蓝色"))
                .build());
        nodeOutputMapper.insert(LaunchNodeOutputDO.builder()
                .processId(PROCESS_ID).nodeCode("STYLING_PLAN_OUTPUT").styleId(0L)
                .outputCode("compositionDesc").dataType("Text")
                .content("全身居中").taskId("task-req-1").build());
    }

    private MaterialDO insertImageMaterial(String name, String url) {
        MaterialDO material = MaterialDO.builder()
                .categoryId(1L).materialType(MaterialTypeEnum.IMAGE.getType())
                .name(name).fileUrl(url).resolution("1024x1024").source(1).build();
        materialMapper.insert(material);
        return material;
    }

    private AiGenerationPlanMatrixDTO.Value matrixValue(String value, String label, String prompt) {
        AiGenerationPlanMatrixDTO.Value v = new AiGenerationPlanMatrixDTO.Value();
        v.setValue(value);
        v.setLabel(label);
        v.setPrompt(prompt);
        return v;
    }

    private AiGenerationPlanMatrixDTO.Dimension matrixDim(String dimension, String label,
                                                         AiGenerationPlanMatrixDTO.Value... values) {
        AiGenerationPlanMatrixDTO.Dimension d = new AiGenerationPlanMatrixDTO.Dimension();
        d.setDimension(dimension);
        d.setLabel(label);
        d.setValues(List.of(values));
        return d;
    }

    private AiGenerationPlanMatrixDTO matrix(AiGenerationPlanMatrixDTO.Dimension... dims) {
        AiGenerationPlanMatrixDTO m = new AiGenerationPlanMatrixDTO();
        m.setDimensions(List.of(dims));
        return m;
    }

    private AiGenerationPlanItemReqDTO t2iItem(Long refId) {
        AiGenParamsDTO params = new AiGenParamsDTO();
        params.setSizeTier("1K");
        params.setRatio("1:1");
        params.setCount(1);
        AiGenerationPlanItemReqDTO item = new AiGenerationPlanItemReqDTO();
        item.setLabel("正面参考图");
        item.setGenType(AiGenTypeEnum.IMAGE.getType());
        item.setModelId(IMAGE_MODEL_ID);
        item.setParams(params);
        item.setRefMaterialIds(List.of(refId));
        return item;
    }

    private AiGenerationPlanItemReqDTO editItem(Long refId) {
        AiGenParamsDTO params = new AiGenParamsDTO();
        params.setFunction("description_edit");
        params.setStrength(0.6);
        AiGenerationPlanItemReqDTO item = new AiGenerationPlanItemReqDTO();
        item.setLabel("一键换色");
        item.setGenType(AiGenTypeEnum.IMAGE.getType());
        item.setModelId(EDIT_MODEL_ID);
        item.setParams(params);
        item.setRefMaterialIds(List.of(refId));
        return item;
    }

    private AiGenerationPlanCreateReqDTO planReq(String requestId, Long promptId, Long refId) {
        AiGenParamsDTO baseParams = new AiGenParamsDTO();
        baseParams.setSizeTier("1K");
        baseParams.setRatio("1:1");
        baseParams.setCount(1);
        AiGenerationPlanCreateReqDTO req = new AiGenerationPlanCreateReqDTO();
        req.setRequestId(requestId);
        req.setProcessId(PROCESS_ID);
        req.setNodeCode("IMAGE_GENERATION");
        req.setStyleId(0L);
        req.setGenType(AiGenTypeEnum.IMAGE.getType());
        req.setModelId(IMAGE_MODEL_ID);
        req.setParams(baseParams);
        req.setPromptId(promptId);
        req.setRefMaterialIds(List.of(refId));
        req.setItems(List.of(t2iItem(refId), editItem(refId)));
        req.setMatrix(matrix(
                matrixDim("color", "颜色",
                        matrixValue("red", "红色", "服装换为红色"),
                        matrixValue("blue", "蓝色", "服装换为蓝色")),
                matrixDim("scene", "场景",
                        matrixValue("studio", "棚拍", "纯白影棚背景"),
                        matrixValue("street", "街拍", "城市街拍背景"))));
        return req;
    }

    private void completeWithMockProvider(AiGenerationTaskDO task, MaterialDO genA, MaterialDO genB) {
        task.setStatus(AiGenerationStatusEnum.SUCCEEDED.getStatus());
        task.setResultMaterialIds(List.of(genA.getId(), genB.getId()));
        taskMapper.updateById(task);

        String callType = EDIT_MODEL_ID.equals(task.getModelId())
                ? AiGenerationCallDO.TYPE_IMAGE_EDIT : AiGenerationCallDO.TYPE_IMAGE_GENERATION;
        String idempotencyKey = "e2e:call:" + task.getId() + ":1";
        Map<String, Object> requestSnapshot = new LinkedHashMap<>();
        requestSnapshot.put("prompt", task.getPromptSnapshot());
        requestSnapshot.put("refMaterialIds", task.getRefMaterialIds());
        requestSnapshot.put("authorization", "Bearer " + SECRET);
        AiGenerationCallDO call = callService.startCall(task, callType, 0, idempotencyKey,
                AiPlatformEnum.TONG_YI.getPlatform(), "wanx2.1-imageedit", "", requestSnapshot);
        AiGenerationCallDO duplicate = callService.startCall(task, callType, 0, idempotencyKey,
                AiPlatformEnum.TONG_YI.getPlatform(), "wanx2.1-imageedit", "", requestSnapshot);
        assertEquals(call.getId(), duplicate.getId());

        List<String> urls = List.of(genA.getFileUrl(), genB.getFileUrl());
        Map<String, Object> responseSnapshot = new LinkedHashMap<>();
        responseSnapshot.put("code", "SUCCESS");
        responseSnapshot.put("urls", urls);
        responseSnapshot.put("debug", "Authorization: Bearer " + SECRET);
        callService.markSucceeded(call.getId(), "mock-ext-" + task.getId(), responseSnapshot,
                Map.of("candidateCount", 2), urls);

        candidateService.recordGeneratedCandidates(task, List.of(
                new AiGenerationCandidateService.GeneratedResult(genA.getId(), genA.getFileUrl(),
                        genA.getName(), genA.getResolution()),
                new AiGenerationCandidateService.GeneratedResult(genB.getId(), genB.getFileUrl(),
                        genB.getName(), genB.getResolution())));
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> assetsOf(Object content) {
        return (List<Map<String, Object>>) content;
    }

    private static long num(Object value) {
        return ((Number) value).longValue();
    }

    @Test
    public void testFullPipeline_mockProvider_traceableAndImmutable() {
        // 1. 需求单结构化字段落库 → 需求单变量
        insertRequirementSheet();

        // 2. 扩写仅返回建议与账本，不写业务表；人工确认后才保存模板
        PromptAssistRespDTO assist = stubAssistSuccess();
        assertFalse(assist.getDegraded());
        assertEquals("SUCCEEDED", assist.getStatus());
        assertNotNull(assist.getCallId());
        AiGenerationCallDO assistCall = callMapper.selectById(assist.getCallId());
        assertEquals(AiGenerationCallDO.TYPE_PROMPT_ASSIST, assistCall.getCallType());
        assertEquals(AiGenerationCallDO.STATUS_SUCCEEDED, assistCall.getStatus());
        assertNull(assistCall.getTaskId());
        assertEquals(0L, promptMapper.selectCount());
        assertEquals(0L, taskMapper.selectCount());

        Long v1Id = insertPromptTemplate(assist);
        PromptDO v1 = promptMapper.selectById(v1Id);
        assertEquals(TEMPLATE_CODE, v1.getTemplateCode());
        assertEquals(1, v1.getVersion());

        // 3. 计划预览：模板 v1 + 需求单变量 + 参考图 + 颜色×场景矩阵展开 2×2×2=8 项（阈值边界不触发二次审批）
        MaterialDO ref = insertImageMaterial("ref-main", "https://mock.local/ref/main.png");
        AiGenerationPlanCreateReqDTO req = planReq("e2e-plan-1", v1Id, ref.getId());
        AiGenerationPlanRespDTO preview = planService.preview(req);

        assertEquals(AiGenerationPlanDO.STATUS_PENDING_APPROVAL, preview.getStatus());
        assertEquals(8, preview.getItems().size());
        assertEquals(8, preview.getItemCount());
        assertEquals(8, preview.getApprovalThreshold());
        assertFalse(preview.getRequiresSecondaryApproval());
        assertEquals(0L, taskMapper.selectCount());
        assertEquals(1L, callMapper.selectCount());
        assertEquals(2, preview.getMatrix().getDimensions().size());

        AiGenerationPlanItemRespDTO firstItem = preview.getItems().get(0);
        assertEquals(TEMPLATE_CODE, firstItem.getPromptTemplateCode());
        assertEquals(1, firstItem.getPromptVersion());
        assertEquals(v1Id, firstItem.getPromptId());
        assertEquals("模糊, 畸形", firstItem.getPromptNegativePrompt());
        assertEquals("25岁女性", firstItem.getPromptVariables().get("persona_role"));
        assertEquals("纯白影棚", firstItem.getPromptVariables().get("scene"));
        assertEquals("侧身回眸", firstItem.getPromptVariables().get("action"));
        assertEquals("全身居中", firstItem.getPromptVariables().get("composition"));
        assertEquals("红色、蓝色", firstItem.getPromptVariables().get("color_list"));
        assertEquals(List.of(ref.getId()), firstItem.getRefMaterialIds());
        assertTrue(firstItem.getPromptSnapshot().contains("白色棉麻连衣裙"));
        assertTrue(firstItem.getPromptSnapshot().contains("25岁女性"));
        assertTrue(firstItem.getPromptSnapshot().contains("全身居中"));
        assertTrue(firstItem.getPromptSnapshot().contains("服装换为红色"));
        assertEquals(Map.of("color", "red", "scene", "studio"), firstItem.getMatrixValues());
        long editItemCount = preview.getItems().stream()
                .filter(item -> EDIT_MODEL_ID.equals(item.getModelId())).count();
        long t2iItemCount = preview.getItems().stream()
                .filter(item -> IMAGE_MODEL_ID.equals(item.getModelId())).count();
        assertEquals(4, t2iItemCount);
        assertEquals(4, editItemCount);
        AiGenerationPlanItemRespDTO editGeneratedItem = preview.getItems().stream()
                .filter(item -> EDIT_MODEL_ID.equals(item.getModelId())).findFirst().orElseThrow();
        assertEquals("description_edit", editGeneratedItem.getParams().getFunction());
        assertEquals(ref.getFileUrl(), editGeneratedItem.getParams().getBaseImageUrl());

        // 4. 人工编辑模板生成 v2：旧版本行与已固化计划项快照不可变
        PromptSaveReqDTO v2Req = new PromptSaveReqDTO();
        v2Req.setId(v1Id);
        v2Req.setCategoryId(v1.getCategoryId());
        v2Req.setTemplateCode(TEMPLATE_CODE);
        v2Req.setName("E2E 主图提示词 v2");
        v2Req.setSystemPrompt("第二版系统提示词 {{persona_role}}");
        v2Req.setUserPrompt("第二版用户提示词 {{action}}");
        v2Req.setVariables(List.of(PromptVariableDTO.builder().name("persona_role").required(true).build(),
                PromptVariableDTO.builder().name("action").required(true).build()));
        Long v2Id = promptService.savePrompt(v2Req);
        assertNotEquals(v1Id, v2Id);
        PromptDO v1After = promptMapper.selectById(v1Id);
        assertEquals(v1.getUserPrompt(), v1After.getUserPrompt());
        assertEquals(1, v1After.getVersion());
        assertEquals(2, promptMapper.selectById(v2Id).getVersion());
        assertEquals(2, promptService.getPromptVersions(TEMPLATE_CODE).size());
        assertEquals(1, preview.getItems().get(0).getPromptVersion());

        // 5. 审批门禁：未审批不建任务，审批后每条目建独立任务，重复审批幂等
        assertTrue(planService.approve(preview.getId()));
        assertEquals(AiGenerationPlanDO.STATUS_APPROVED, planMapper.selectById(preview.getId()).getStatus());
        assertTrue(planService.approve(preview.getId()));
        assertEquals(8L, taskMapper.selectCount());
        verify(imageExecutor, times(8)).dispatch(anyLong());

        List<AiGenerationPlanItemDO> items = planItemMapper.selectListByPlanId(preview.getId());
        assertEquals(8, items.size());
        for (AiGenerationPlanItemDO item : items) {
            AiGenerationTaskDO task = taskMapper.selectById(item.getTaskId());
            assertNotNull(task);
            assertEqualsAIGenerationPlanTask(task, item, preview.getId(), v1Id, ref.getId());
            assertFalse(task.getPromptSnapshot().contains("第二版"));
        }

        // 6. mock Provider 完成：账本（含快照脱敏/幂等）→ 结果素材 → 生成候选
        for (AiGenerationPlanItemDO item : items) {
            AiGenerationTaskDO task = taskMapper.selectById(item.getTaskId());
            MaterialDO genA = insertImageMaterial("gen-" + item.getId() + "-a",
                    "https://mock.local/gen/" + item.getId() + "-a.png");
            MaterialDO genB = insertImageMaterial("gen-" + item.getId() + "-b",
                    "https://mock.local/gen/" + item.getId() + "-b.png");
            completeWithMockProvider(task, genA, genB);
        }
        assertEquals(8, callMapper.selectListByPlanId(preview.getId()).size());
        List<AiGenerationCallDO> planCalls = callService.listByPlanId(preview.getId());
        assertEquals(8, planCalls.size());
        for (AiGenerationCallDO call : planCalls) {
            assertEquals(AiGenerationCallDO.STATUS_SUCCEEDED, call.getStatus());
            assertNotNull(call.getPlanId());
            assertNotNull(call.getPlanItemId());
            assertFalse(call.getRequestSnapshot().contains(SECRET));
            assertFalse(call.getResponseSnapshot().contains(SECRET));
            assertFalse(call.getOutputSnapshot().contains(SECRET));
            assertFalse(call.getErrorMsg().contains(SECRET));
            assertEquals(2, call.getResultUrls().size());
        }
        AiGenerationPlanCallSummaryRespDTO summary = planService.getPlanCalls(preview.getId());
        assertEquals(8, summary.getTotalCalls());
        assertEquals(8, summary.getSucceededCalls());
        assertEquals(8, summary.getItems().size());
        assertFalse(JsonUtils.toJsonString(summary).contains(SECRET));
        for (AiGenerationPlanCallSummaryRespDTO.ItemSummary itemSummary : summary.getItems()) {
            assertEquals(1, itemSummary.getTotalCalls());
            assertEquals(1, itemSummary.getSucceededCalls());
            assertNotNull(itemSummary.getMatrixValues());
            for (AiGenerationCallRespDTO callResp : itemSummary.getCalls()) {
                assertFalse(String.valueOf(callResp.getRequestSnapshot()).contains(SECRET));
                assertFalse(String.valueOf(callResp.getResponseSnapshot()).contains(SECRET));
            }
        }

        // 7. 候选选图：每条目选用第 2 张候选 → 节点输出按计划项合并，仍单行
        Map<Long, Long> selectedCandidateByPlanItem = new LinkedHashMap<>();
        for (AiGenerationPlanItemDO item : items) {
            List<AiGenerationCandidateRespDTO> candidates = candidateService.getCandidateList(item.getTaskId());
            assertEquals(2, candidates.size());
            assertEquals(List.of(ref.getId()), candidates.get(0).getOriginalMaterialIds());
            AiGenerationCandidateRespDTO selected = candidateService.select(item.getTaskId(),
                    candidates.get(1).getId());
            selectedCandidateByPlanItem.put(item.getId(), selected.getId());
        }
        LaunchNodeOutputDO output = nodeOutputMapper.selectByUnique(
                PROCESS_ID, "IMAGE_GENERATION", 0L, "model");
        assertNotNull(output);
        assertEquals("ImageAsset[]", output.getDataType());
        List<Map<String, Object>> mergedAssets = assetsOf(output.getContent());
        assertEquals(8, mergedAssets.size());

        // 8. 审核节点解析（styleScope=ALL → style_id=0）拿到全部选用结果与溯源信息
        NodeOutputResolveReqDTO resolveReq = new NodeOutputResolveReqDTO();
        resolveReq.setProcessId(PROCESS_ID);
        resolveReq.setSourceNodeCode("IMAGE_GENERATION");
        resolveReq.setOutputCode("model");
        resolveReq.setExpectedDataType("ImageAsset[]");
        resolveReq.setStyleScope("ALL");
        NodeOutputResolveRespDTO resolved = nodeOutputService.resolve(resolveReq);
        assertEquals("ImageAsset[]", resolved.getDataType());
        List<Map<String, Object>> resolvedAssets = assetsOf(resolved.getContent());
        assertEquals(8, resolvedAssets.size());
        for (AiGenerationPlanItemDO item : items) {
            Map<String, Object> asset = resolvedAssets.stream()
                    .filter(a -> a.get("planItemId") != null
                            && num(a.get("planItemId")) == item.getId())
                    .findFirst().orElseThrow();
            assertEquals(selectedCandidateByPlanItem.get(item.getId()).longValue(), num(asset.get("candidateId")));
            assertEquals(item.getTaskId().longValue(), num(asset.get("taskId")));
            assertEquals(AiCandidateSourceEnum.GENERATED.getSourceType().longValue(), num(asset.get("sourceType")));
            assertEquals(ref.getId().longValue(), ((List<?>) asset.get("originalMaterialIds")).stream()
                    .map(v -> ((Number) v).longValue()).findFirst().orElseThrow());
        }

        // 9. 精修替换：上传精修素材 → 自动选用并替换对应计划项输出，节点输出仍单行 8 资产
        AiGenerationPlanItemDO firstPlanItem = items.get(0);
        MaterialDO refinedMaterial = insertImageMaterial("refined-first", "https://mock.local/refined/first.png");
        AiGenerationCandidateRespDTO refined = candidateService.addRefined(firstPlanItem.getTaskId(),
                refinedMaterial.getId());
        assertEquals(AiCandidateSourceEnum.REFINED.getSourceType(), refined.getSourceType());
        assertEquals(selectedCandidateByPlanItem.get(firstPlanItem.getId()), refined.getParentCandidateId());
        assertEquals(refinedMaterial.getId(), refined.getRefinedMaterialId());
        assertEquals(refinedMaterial.getFileUrl(), refined.getRefinedUrl());
        assertEquals(3, candidateService.getCandidateList(firstPlanItem.getTaskId()).size());

        NodeOutputResolveRespDTO afterRefine = nodeOutputService.resolve(resolveReq);
        List<Map<String, Object>> refinedAssets = assetsOf(afterRefine.getContent());
        assertEquals(8, refinedAssets.size());
        Map<String, Object> refinedAsset = refinedAssets.stream()
                .filter(a -> a.get("planItemId") != null && num(a.get("planItemId")) == firstPlanItem.getId())
                .findFirst().orElseThrow();
        assertEquals(refinedMaterial.getId().longValue(), num(refinedAsset.get("materialId")));
        assertEquals(refinedMaterial.getFileUrl(), refinedAsset.get("url"));
        assertEquals(refined.getSourceType().longValue(), num(refinedAsset.get("sourceType")));
        assertEquals(refined.getId(), num(refinedAsset.get("candidateId")));
        assertEquals(refinedMaterial.getFileUrl(), refinedAsset.get("refinedUrl"));
        assertNotNull(refinedAsset.get("generatedMaterialId"));
        assertEquals(2L, nodeOutputMapper.selectCount());
    }

    private void assertEqualsAIGenerationPlanTask(AiGenerationTaskDO task, AiGenerationPlanItemDO item,
                                                 Long planId, Long v1Id, Long refId) {
        assertNotNull(task);
        assertEquals(planId, task.getPlanId());
        assertEquals(item.getId(), task.getPlanItemId());
        assertEquals("plan:" + planId + ":item:" + item.getId(), task.getRequestId());
        assertEquals(AiGenerationStatusEnum.PENDING.getStatus(), task.getStatus());
        assertEquals(PROCESS_ID, task.getProcessId());
        assertEquals("IMAGE_GENERATION", task.getNodeCode());
        assertEquals(0L, task.getStyleId());
        assertEquals(v1Id, task.getPromptId());
        assertEquals(TEMPLATE_CODE, task.getPromptTemplateCode());
        assertEquals(1, task.getPromptVersion());
        assertEquals("模糊, 畸形", task.getPromptNegativePrompt());
        assertEquals("25岁女性", task.getPromptVariables().get("persona_role"));
        assertEquals("纯白影棚", task.getPromptVariables().get("scene"));
        assertEquals("侧身回眸", task.getPromptVariables().get("action"));
        assertEquals("全身居中", task.getPromptVariables().get("composition"));
        assertEquals("红色、蓝色", task.getPromptVariables().get("color_list"));
        assertEquals(List.of(refId), task.getRefMaterialIds());
        assertTrue(task.getPromptSnapshot().contains("白色棉麻连衣裙"));
        String snapshot = task.getPromptSnapshot();
        String color = item.getMatrixValues().get("color");
        assertTrue(snapshot.contains("red".equals(color) ? "服装换为红色" : "服装换为蓝色"));
        String scene = item.getMatrixValues().get("scene");
        assertTrue(snapshot.contains("studio".equals(scene) ? "纯白影棚背景" : "城市街拍背景"));
        if (EDIT_MODEL_ID.equals(task.getModelId())) {
            assertEquals("description_edit", task.getParams().getFunction());
            assertEquals("https://mock.local/ref/main.png", task.getParams().getBaseImageUrl());
        } else {
            assertEquals(IMAGE_MODEL_ID, task.getModelId());
            assertEquals("1K", task.getParams().getSizeTier());
        }
    }

    @Test
    public void testOverThresholdMatrix_secondaryApprovalGate_beforeAnyTaskCreated() {
        AiGenerationPlanCreateReqDTO req = new AiGenerationPlanCreateReqDTO();
        AiGenParamsDTO params = new AiGenParamsDTO();
        params.setSizeTier("1K");
        params.setRatio("1:1");
        params.setCount(1);
        req.setRequestId("e2e-plan-secondary");
        req.setProcessId(PROCESS_ID);
        req.setNodeCode("IMAGE_GENERATION");
        req.setStyleId(0L);
        req.setGenType(AiGenTypeEnum.IMAGE.getType());
        req.setModelId(IMAGE_MODEL_ID);
        req.setParams(params);
        req.setPromptId(0L);
        req.setPrompt("批量矩阵基础提示词");
        req.setMatrix(matrix(
                matrixDim("color", "颜色",
                        matrixValue("red", "红", "换红"),
                        matrixValue("green", "绿", "换绿"),
                        matrixValue("blue", "蓝", "换蓝")),
                matrixDim("scene", "场景",
                        matrixValue("studio", "棚拍", "棚拍"),
                        matrixValue("street", "街拍", "街拍"),
                        matrixValue("outdoor", "外景", "外景"))));

        AiGenerationPlanRespDTO preview = planService.preview(req);
        assertEquals(9, preview.getItemCount());
        assertEquals(8, preview.getApprovalThreshold());
        assertTrue(preview.getRequiresSecondaryApproval());
        assertEquals(0L, taskMapper.selectCount());

        assertTrue(planService.approve(preview.getId()));
        assertEquals(AiGenerationPlanDO.STATUS_PENDING_SECONDARY_APPROVAL,
                planMapper.selectById(preview.getId()).getStatus());
        assertEquals(0L, taskMapper.selectCount());
        verify(imageExecutor, never()).dispatch(anyLong());

        assertServiceException(() -> planService.approve(preview.getId()), AI_PLAN_SECONDARY_APPROVAL_REQUIRED);
        assertEquals(0L, taskMapper.selectCount());

        assertTrue(planService.secondApprove(preview.getId()));
        assertEquals(AiGenerationPlanDO.STATUS_APPROVED,
                planMapper.selectById(preview.getId()).getStatus());
        assertEquals(9L, taskMapper.selectCount());
        assertTrue(planService.secondApprove(preview.getId()));
        assertEquals(9L, taskMapper.selectCount());

        List<AiGenerationPlanItemDO> items = planItemMapper.selectListByPlanId(preview.getId());
        assertEquals(9, items.size());
        assertTrue(items.stream().allMatch(item -> item.getTaskId() != null && item.getTaskId() > 0));
        ArgumentCaptor<Long> dispatched = ArgumentCaptor.forClass(Long.class);
        verify(imageExecutor, times(9)).dispatch(dispatched.capture());
        assertEquals(9, dispatched.getAllValues().stream().filter(Objects::nonNull).distinct().count());

        AiGenerationPlanCreateReqDTO oversize = new AiGenerationPlanCreateReqDTO();
        oversize.setRequestId("e2e-plan-quota");
        oversize.setProcessId(PROCESS_ID);
        oversize.setNodeCode("IMAGE_GENERATION");
        oversize.setGenType(AiGenTypeEnum.IMAGE.getType());
        oversize.setModelId(IMAGE_MODEL_ID);
        oversize.setParams(params);
        oversize.setPrompt("配额");
        List<AiGenerationPlanMatrixDTO.Value> values = new ArrayList<>();
        for (int i = 0; i < 101; i++) {
            values.add(matrixValue("v" + i, "值" + i, null));
        }
        AiGenerationPlanMatrixDTO.Dimension dim = new AiGenerationPlanMatrixDTO.Dimension();
        dim.setDimension("variant");
        dim.setLabel("变体");
        dim.setValues(values);
        oversize.setMatrix(matrix(dim));
        assertServiceException(() -> planService.preview(oversize), AI_PLAN_QUOTA_EXCEEDED, 101, 100);
        assertEquals(1L, planMapper.selectCount());
    }

    @Test
    public void testSecretNeverLeaksIntoLogsOrSnapshots() {
        Logger root = (Logger) LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        root.addAppender(appender);
        try {
            when(chatModel.call(any(Prompt.class))).thenThrow(new RuntimeException(
                    "上游调用失败 Authorization: Bearer " + SECRET));
            PromptAssistReqDTO req = new PromptAssistReqDTO();
            req.setRequestId("e2e-assist-fail");
            req.setRequirement("红色毛衣需求 key=" + SECRET);
            req.setOriginalPrompt("原有手工提示词 Bearer " + SECRET);

            PromptAssistRespDTO resp = promptAssistService.assist(req);

            assertTrue(resp.getDegraded());
            assertEquals("DEGRADED", resp.getStatus());
            assertEquals("原有手工提示词 Bearer " + SECRET, resp.getPrompt());
            AiGenerationCallDO call = callMapper.selectById(resp.getCallId());
            assertEquals(AiGenerationCallDO.STATUS_FAILED, call.getStatus());
            assertFalse(String.valueOf(call.getRequestSnapshot()).contains(SECRET));
            assertFalse(String.valueOf(call.getResponseSnapshot()).contains(SECRET));
            assertFalse(String.valueOf(call.getOutputSnapshot()).contains(SECRET));
            assertFalse(String.valueOf(call.getErrorMsg()).contains(SECRET));
            assertTrue(call.getErrorMsg().contains("Bearer ***"));

            List<String> logged = appender.list.stream()
                    .map(event -> String.valueOf(event.getFormattedMessage()))
                    .toList();
            for (String message : logged) {
                assertFalse(message.contains(SECRET), "日志泄漏密钥: " + message);
            }
        } finally {
            root.detachAppender(appender);
        }
    }

}
