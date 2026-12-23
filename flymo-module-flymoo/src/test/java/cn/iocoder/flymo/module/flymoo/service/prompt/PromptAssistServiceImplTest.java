package cn.iocoder.flymo.module.flymoo.service.prompt;

import cn.iocoder.flymo.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.flymo.module.ai.dal.dataobject.model.AiModelDO;
import cn.iocoder.flymo.module.ai.service.model.AiModelService;
import cn.iocoder.flymo.module.flymoo.controller.admin.prompt.vo.PromptAssistReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.prompt.vo.PromptAssistRespDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationCallDO;
import cn.iocoder.flymo.module.flymoo.dal.mysql.aigeneration.AiGenerationCallMapper;
import cn.iocoder.flymo.module.flymoo.service.aigeneration.AiGenerationCallServiceImpl;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * {@link PromptAssistServiceImpl} 的单元测试（H2 + stub ChatModel）：成功扩写与账本记录、
 * 失败/超时/非法响应降级回退原文、密钥不落入快照与错误信息。
 */
@Import({PromptAssistServiceImpl.class, AiGenerationCallServiceImpl.class})
public class PromptAssistServiceImplTest extends BaseDbUnitTest {

    private static final Long MODEL_ID = 66L;

    @Resource
    private PromptAssistServiceImpl assistService;

    @Resource
    private AiGenerationCallMapper callMapper;

    @Resource
    private AiGenerationCallServiceImpl callService;

    @MockitoBean
    private AiModelService aiModelService;

    private ChatModel chatModel;

    @BeforeEach
    public void setUp() {
        chatModel = mock(ChatModel.class);
        AiModelDO model = AiModelDO.builder()
                .id(MODEL_ID).name("qwen-plus").model("qwen-plus")
                .platform("TongYi").type(1).status(0).build();
        when(aiModelService.getRequiredDefaultModel(1)).thenReturn(model);
        when(aiModelService.getChatModel(MODEL_ID)).thenReturn(chatModel);
    }

    private ChatResponse response(String content) {
        return new ChatResponse(List.of(new Generation(new AssistantMessage(content))));
    }

    private PromptAssistReqDTO req(String requirement, String originalPrompt) {
        PromptAssistReqDTO req = new PromptAssistReqDTO();
        req.setRequestId("req-" + System.nanoTime());
        req.setRequirement(requirement);
        req.setOriginalPrompt(originalPrompt);
        return req;
    }

    @Test
    public void testAssist_success_returnsStructuredSuggestionAndRecordsLedger() {
        String json = "{\"subject\":\"白色连衣裙\",\"color\":\"米白\",\"fabric\":\"棉麻\",\"scene\":\"海边\","
                + "\"light\":\"自然侧逆光\",\"composition\":\"全身居中\",\"action\":\"转身微笑\","
                + "\"negativePrompt\":\"模糊, 畸形\",\"prompt\":\"白色棉麻连衣裙，海边自然侧逆光，全身居中，转身微笑\"}";
        when(chatModel.call(any(Prompt.class))).thenReturn(response("```json\n" + json + "\n```"));

        PromptAssistRespDTO resp = assistService.assist(req("海边白裙，棉麻面料", "白裙"));

        assertFalse(resp.getDegraded());
        assertEquals("SUCCEEDED", resp.getStatus());
        assertEquals("白色连衣裙", resp.getSubject());
        assertEquals("米白", resp.getColor());
        assertEquals("棉麻", resp.getFabric());
        assertEquals("海边", resp.getScene());
        assertEquals("自然侧逆光", resp.getLight());
        assertEquals("全身居中", resp.getComposition());
        assertEquals("转身微笑", resp.getAction());
        assertEquals("模糊, 畸形", resp.getNegativePrompt());
        assertEquals("白色棉麻连衣裙，海边自然侧逆光，全身居中，转身微笑", resp.getPrompt());
        assertNotNull(resp.getCallId());

        ArgumentCaptor<Prompt> captor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).call(captor.capture());
        String sent = captor.getValue().getContents();
        assertTrue(sent.contains("海边白裙，棉麻面料"));
        assertTrue(sent.contains("白裙"));
        assertTrue(sent.contains("negativePrompt"));

        AiGenerationCallDO call = callMapper.selectById(resp.getCallId());
        assertNotNull(call);
        assertNull(call.getTaskId());
        assertEquals(AiGenerationCallDO.TYPE_PROMPT_ASSIST, call.getCallType());
        assertEquals(AiGenerationCallDO.STATUS_SUCCEEDED, call.getStatus());
        assertEquals("TongYi", call.getProviderPlatform());
        assertEquals("qwen-plus", call.getProviderModel());
        assertTrue(call.getRequestSnapshot().contains("海边白裙，棉麻面料"));
        assertTrue(call.getResponseSnapshot().contains("白色棉麻连衣裙"));
        assertTrue(call.getOutputSnapshot().contains("米白"));
        assertEquals("", call.getErrorMsg());
    }

    @Test
    public void testAssist_repeatSameRequestId_returnsCachedResultWithoutSecondCall() {
        String json = "{\"subject\":\"白色连衣裙\",\"negativePrompt\":\"模糊\",\"prompt\":\"白色连衣裙海边全身照\"}";
        when(chatModel.call(any(Prompt.class))).thenReturn(response(json));
        PromptAssistReqDTO req = req("海边白裙", "原提示词");
        req.setRequestId("req-repeat-success");

        PromptAssistRespDTO first = assistService.assist(req);
        PromptAssistRespDTO second = assistService.assist(req);

        verify(chatModel, times(1)).call(any(Prompt.class));
        assertEquals(first.getCallId(), second.getCallId());
        assertEquals("SUCCEEDED", second.getStatus());
        assertFalse(second.getDegraded());
        assertEquals("白色连衣裙", second.getSubject());
        assertEquals("模糊", second.getNegativePrompt());
        assertEquals("白色连衣裙海边全身照", second.getPrompt());
        assertEquals("海边白裙", second.getRawRequirement());
        assertEquals(1L, callMapper.selectCount());
    }

    @Test
    public void testAssist_repeatWhileStarted_doesNotCallProviderAgain() {
        callService.startAssistCall("assist:req-repeat-started", "TongYi", "qwen-plus",
                Map.of("requirement", "绿色外套"));
        PromptAssistReqDTO req = req("绿色外套", "原提示词");
        req.setRequestId("req-repeat-started");

        PromptAssistRespDTO resp = assistService.assist(req);

        verifyNoInteractions(chatModel);
        assertTrue(resp.getDegraded());
        assertEquals("DEGRADED", resp.getStatus());
        assertEquals("原提示词", resp.getPrompt());
        assertTrue(resp.getMessage().contains("处理中"));
        assertEquals(1L, callMapper.selectCount());
    }

    @Test
    public void testAssist_failure_degradesToOriginalPromptAndSanitizesSecret() {
        when(chatModel.call(any(Prompt.class)))
                .thenThrow(new RuntimeException("调用失败 Authorization: Bearer sk-secret-key-1234567890"));

        PromptAssistRespDTO resp = assistService.assist(req("红色毛衣需求", "原有手工提示词"));

        assertTrue(resp.getDegraded());
        assertEquals("DEGRADED", resp.getStatus());
        assertEquals("原有手工提示词", resp.getPrompt());
        assertEquals("红色毛衣需求", resp.getRawRequirement());
        assertNotNull(resp.getCallId());

        AiGenerationCallDO call = callMapper.selectById(resp.getCallId());
        assertEquals(AiGenerationCallDO.STATUS_FAILED, call.getStatus());
        assertFalse(call.getErrorMsg().contains("sk-secret-key-1234567890"));
        assertTrue(call.getErrorMsg().contains("Bearer ***"));
        assertFalse(String.valueOf(call.getRequestSnapshot()).contains("sk-secret-key-1234567890"));
        assertFalse(String.valueOf(call.getResponseSnapshot()).contains("sk-secret-key-1234567890"));
    }

    @Test
    public void testAssist_noOriginalPrompt_degradesToRequirement() {
        when(chatModel.call(any(Prompt.class))).thenReturn(response("不是 JSON 的回答"));

        PromptAssistRespDTO resp = assistService.assist(req("蓝色衬衫", null));

        assertTrue(resp.getDegraded());
        assertEquals("蓝色衬衫", resp.getPrompt());
        AiGenerationCallDO call = callMapper.selectById(resp.getCallId());
        assertEquals(AiGenerationCallDO.STATUS_FAILED, call.getStatus());
    }

    @Test
    public void testAssist_snapshotSanitizesSecretFromRequest() {
        String json = "{\"subject\":\"衬衫\",\"prompt\":\"蓝色衬衫\"}";
        when(chatModel.call(any(Prompt.class))).thenReturn(response(json));
        PromptAssistReqDTO req = req("需求含 key=sk-leak-abcdef1234567890", "原提示词 Bearer sk-leak-abcdef1234567890");

        PromptAssistRespDTO resp = assistService.assist(req);

        assertFalse(resp.getDegraded());
        AiGenerationCallDO call = callMapper.selectById(resp.getCallId());
        assertFalse(call.getRequestSnapshot().contains("sk-leak-abcdef1234567890"));
        assertFalse(call.getOutputSnapshot().contains("sk-leak-abcdef1234567890"));
        assertFalse(call.getErrorMsg().contains("sk-leak-abcdef1234567890"));
    }

    @Test
    public void testAssist_timeout_degradesAndMarksLedgerFailed() throws Exception {
        CountDownLatch release = new CountDownLatch(1);
        when(chatModel.call(any(Prompt.class))).thenAnswer(invocation -> {
            release.await(5, TimeUnit.SECONDS);
            return response("{\"prompt\":\"迟到结果\"}");
        });
        ReflectionTestUtils.setField(assistService, "timeoutSeconds", 0L);
        try {
            PromptAssistRespDTO resp = assistService.assist(req("超时需求", "兜底原文"));

            assertTrue(resp.getDegraded());
            assertEquals("兜底原文", resp.getPrompt());
            AiGenerationCallDO call = callMapper.selectById(resp.getCallId());
            assertEquals(AiGenerationCallDO.STATUS_FAILED, call.getStatus());
            assertTrue(call.getErrorMsg().contains("超时"));
        } finally {
            release.countDown();
            ReflectionTestUtils.setField(assistService, "timeoutSeconds", 15L);
        }
    }

    @Test
    public void testAssist_modelNotConfigured_degradesWithoutBlockingAndNoLedgerRow() {
        when(aiModelService.getRequiredDefaultModel(1)).thenThrow(new RuntimeException("未配置对话模型"));

        PromptAssistRespDTO resp = assistService.assist(req("绿色外套", "原提示词"));

        assertTrue(resp.getDegraded());
        assertEquals("原提示词", resp.getPrompt());
        assertNull(resp.getCallId());
        assertEquals(0L, callMapper.selectCount());
    }

}
