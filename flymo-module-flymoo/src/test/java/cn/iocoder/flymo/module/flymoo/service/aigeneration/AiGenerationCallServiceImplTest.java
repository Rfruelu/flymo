package cn.iocoder.flymo.module.flymoo.service.aigeneration;

import cn.iocoder.flymo.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationCallDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationTaskDO;
import cn.iocoder.flymo.module.flymoo.dal.mysql.aigeneration.AiGenerationCallMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.aigeneration.AiGenerationTaskMapper;
import cn.iocoder.flymo.module.flymoo.enums.AiGenTypeEnum;
import cn.iocoder.flymo.module.flymoo.enums.AiGenerationStatusEnum;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AiGenerationCallServiceImpl} 的单元测试（H2）：账本幂等、状态流转、复用查询与脱敏快照。
 */
@Import(AiGenerationCallServiceImpl.class)
public class AiGenerationCallServiceImplTest extends BaseDbUnitTest {

    @Resource
    private AiGenerationCallServiceImpl callService;

    @Resource
    private AiGenerationCallMapper callMapper;

    @Resource
    private AiGenerationTaskMapper taskMapper;

    private AiGenerationTaskDO insertTask(Integer status, int retryCount) {
        AiGenerationTaskDO task = AiGenerationTaskDO.builder()
                .processId(100L).nodeCode("IMAGE_GENERATION").styleId(7L)
                .genType(AiGenTypeEnum.IMAGE.getType()).modelId(66L)
                .promptId(0L).promptSnapshot("a white dress")
                .requestId("req-" + System.nanoTime()).externalTaskId("")
                .status(status).errorMsg("").retryCount(retryCount)
                .requestFingerprint("fp-abc")
                .planId(900L).planItemId(901L)
                .build();
        taskMapper.insert(task);
        return task;
    }

    private AiGenerationCallDO start(AiGenerationTaskDO task, String key, String type, int itemIndex,
                                     Object snapshot) {
        return callService.startCall(task, type, itemIndex, key, "TongYi", "wanx2.1-t2i-plus", "", snapshot);
    }

    @Test
    public void testStartCall_persistsStartedWithTaskPlanAndAttempt() {
        AiGenerationTaskDO task = insertTask(AiGenerationStatusEnum.RUNNING.getStatus(), 2);

        AiGenerationCallDO call = start(task, "key-1", AiGenerationCallDO.TYPE_IMAGE_GENERATION, 0,
                Map.of("prompt", "a white dress", "provider", "TongYi"));

        assertNotNull(call.getId());
        AiGenerationCallDO loaded = callMapper.selectById(call.getId());
        assertEquals(call.getId(), loaded.getId());
        assertEquals(task.getId(), loaded.getTaskId());
        assertEquals(900L, loaded.getPlanId());
        assertEquals(901L, loaded.getPlanItemId());
        assertEquals(3, loaded.getAttemptNo());
        assertEquals("fp-abc", loaded.getRequestFingerprint());
        assertEquals(AiGenerationCallDO.STATUS_STARTED, loaded.getStatus());
        assertEquals("TongYi", loaded.getProviderPlatform());
        assertEquals("wanx2.1-t2i-plus", loaded.getProviderModel());
        assertEquals("", loaded.getExternalTaskId());
        assertEquals("", loaded.getErrorMsg());
        assertTrue(loaded.getRequestSnapshot().contains("a white dress"));
    }

    @Test
    public void testStartCall_duplicateIdempotencyKeyReturnsExisting_noSecondRow() {
        AiGenerationTaskDO task = insertTask(AiGenerationStatusEnum.RUNNING.getStatus(), 0);

        AiGenerationCallDO first = start(task, "key-dup", AiGenerationCallDO.TYPE_IMAGE_GENERATION, 0, "snap-1");
        AiGenerationCallDO second = start(task, "key-dup", AiGenerationCallDO.TYPE_IMAGE_GENERATION, 0, "snap-2");

        assertEquals(first.getId(), second.getId());
        assertEquals(1L, callMapper.selectCount());
        assertTrue(callMapper.selectById(first.getId()).getRequestSnapshot().contains("snap-1"));
    }

    @Test
    public void testStartCall_snapshotSanitizesSecretsAndCapsLength() {
        AiGenerationTaskDO task = insertTask(AiGenerationStatusEnum.RUNNING.getStatus(), 0);

        Map<String, Object> snapshotReq = new LinkedHashMap<>();
        snapshotReq.put("authorization", "Bearer abcdef123456");
        snapshotReq.put("key", "sk-1234567890abcdef");
        snapshotReq.put("note", "api_key=plain-secret-value");
        snapshotReq.put("filler", "x".repeat(70000));
        AiGenerationCallDO call = start(task, "key-secret", AiGenerationCallDO.TYPE_VIDEO_SUBMIT, 0, snapshotReq);

        AiGenerationCallDO loaded = callMapper.selectById(call.getId());
        String snapshot = loaded.getRequestSnapshot();
        assertFalse(snapshot.contains("abcdef123456"));
        assertFalse(snapshot.contains("sk-1234567890abcdef"));
        assertFalse(snapshot.contains("plain-secret-value"));
        assertTrue(snapshot.contains("sk-***"));
        assertTrue(snapshot.contains("Bearer ***"));
        assertEquals(60000, snapshot.length());
    }

    @Test
    public void testMarkSucceeded_writesOutputsAndCasOnlyFromStarted() {
        AiGenerationTaskDO task = insertTask(AiGenerationStatusEnum.RUNNING.getStatus(), 0);
        AiGenerationCallDO call = start(task, "key-ok", AiGenerationCallDO.TYPE_IMAGE_GENERATION, 0, "req");

        callService.markSucceeded(call.getId(), "ext-1", Map.of("b", 2), Map.of("urls", List.of("http://u/1.png")),
                List.of("http://u/1.png", "http://u/2.png"));

        AiGenerationCallDO loaded = callMapper.selectById(call.getId());
        assertEquals(AiGenerationCallDO.STATUS_SUCCEEDED, loaded.getStatus());
        assertEquals("ext-1", loaded.getExternalTaskId());
        assertEquals(List.of("http://u/1.png", "http://u/2.png"), loaded.getResultUrls());
        assertTrue(loaded.getResponseSnapshot().contains("\"b\":2"));
        assertTrue(loaded.getOutputSnapshot().contains("http://u/1.png"));

        // 已终态不再被二次流转覆盖
        callService.markFailed(call.getId(), "late", "boom");
        assertEquals(AiGenerationCallDO.STATUS_SUCCEEDED, callMapper.selectById(call.getId()).getStatus());
    }

    @Test
    public void testMarkFailed_and_markOutcomeUnknown_writeSanitizedError() {
        AiGenerationTaskDO task = insertTask(AiGenerationStatusEnum.RUNNING.getStatus(), 0);
        AiGenerationCallDO failed = start(task, "key-fail", AiGenerationCallDO.TYPE_VIDEO_SUBMIT, 0, null);
        AiGenerationCallDO unknown = start(task, "key-unknown", AiGenerationCallDO.TYPE_IMAGE_GENERATION, 0, null);

        callService.markFailed(failed.getId(), "resp", "HTTP 400 key sk-secretvalue123");
        callService.markOutcomeUnknown(unknown.getId(), "resp-unknown", "timeout Bearer tok123456");

        AiGenerationCallDO loadedFailed = callMapper.selectById(failed.getId());
        assertEquals(AiGenerationCallDO.STATUS_FAILED, loadedFailed.getStatus());
        assertFalse(loadedFailed.getErrorMsg().contains("sk-secretvalue123"));
        assertTrue(loadedFailed.getResponseSnapshot().contains("resp"));

        AiGenerationCallDO loadedUnknown = callMapper.selectById(unknown.getId());
        assertEquals(AiGenerationCallDO.STATUS_OUTCOME_UNKNOWN, loadedUnknown.getStatus());
        assertFalse(loadedUnknown.getErrorMsg().contains("tok123456"));
        assertTrue(loadedUnknown.getResponseSnapshot().contains("resp-unknown"));
    }

    @Test
    public void testFindReusableImageUrls_returnsLatestSucceededWithUrls() {
        AiGenerationTaskDO task = insertTask(AiGenerationStatusEnum.RUNNING.getStatus(), 1);
        AiGenerationCallDO failed = start(task, "img-1", AiGenerationCallDO.TYPE_IMAGE_GENERATION, 0, null);
        callService.markFailed(failed.getId(), null, "400");
        AiGenerationCallDO firstOk = start(task, "img-2", AiGenerationCallDO.TYPE_IMAGE_GENERATION, 0, null);
        callService.markSucceeded(firstOk.getId(), "", null, null, List.of("http://u/old.png"));
        AiGenerationCallDO unknown = start(task, "img-3", AiGenerationCallDO.TYPE_IMAGE_GENERATION, 0, null);
        callService.markOutcomeUnknown(unknown.getId(), null, "timeout");
        // 其他类型成功的调用不算底图可复用结果
        AiGenerationCallDO upscale = start(task, "up-1", AiGenerationCallDO.TYPE_UPSCALE, 0, null);
        callService.markSucceeded(upscale.getId(), "", null, null, List.of("http://u/4k.png"));

        assertEquals(List.of("http://u/old.png"), callService.findReusableImageUrls(task.getId()));

        AiGenerationCallDO latestOk = start(task, "img-4", AiGenerationCallDO.TYPE_IMAGE_GENERATION, 1, null);
        callService.markSucceeded(latestOk.getId(), "", null, null, List.of("http://u/new.png"));
        assertEquals(List.of("http://u/new.png"), callService.findReusableImageUrls(task.getId()));
    }

    @Test
    public void testFindReusableImageEditUrls_returnsLatestSucceededEditOnly() {
        AiGenerationTaskDO task = insertTask(AiGenerationStatusEnum.RUNNING.getStatus(), 1);
        AiGenerationCallDO generation = start(task, "gen-1", AiGenerationCallDO.TYPE_IMAGE_GENERATION, 0, null);
        callService.markSucceeded(generation.getId(), "", null, null, List.of("http://u/base.png"));
        AiGenerationCallDO edit = start(task, "edit-1", AiGenerationCallDO.TYPE_IMAGE_EDIT, 0, null);
        callService.markSucceeded(edit.getId(), "", null, null, List.of("http://u/edit.png"));
        assertEquals(List.of("http://u/edit.png"), callService.findReusableImageEditUrls(task.getId()));

        AiGenerationCallDO edit2 = start(task, "edit-2", AiGenerationCallDO.TYPE_IMAGE_EDIT, 0, null);
        callService.markSucceeded(edit2.getId(), "", null, null, List.of("http://u/edit2.png"));
        assertEquals(List.of("http://u/edit2.png"), callService.findReusableImageEditUrls(task.getId()));
    }

    @Test
    public void testFindReusableImageUrls_noneReturnsNull() {
        AiGenerationTaskDO task = insertTask(AiGenerationStatusEnum.RUNNING.getStatus(), 0);
        AiGenerationCallDO started = start(task, "img-n", AiGenerationCallDO.TYPE_IMAGE_GENERATION, 0, null);

        assertNull(callService.findReusableImageUrls(task.getId()));
        callService.markSucceeded(started.getId(), "", null, null, List.of());
        assertNull(callService.findReusableImageUrls(task.getId()));
    }

    @Test
    public void testFindReusableUpscaleUrl_matchesSourceUrlOnly() {
        AiGenerationTaskDO task = insertTask(AiGenerationStatusEnum.RUNNING.getStatus(), 1);
        AiGenerationCallDO a = start(task, "up-a", AiGenerationCallDO.TYPE_UPSCALE, 0, null);
        callMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<AiGenerationCallDO>()
                .eq(AiGenerationCallDO::getId, a.getId())
                .set(AiGenerationCallDO::getSourceUrl, "http://src/a.png"));
        callService.markSucceeded(a.getId(), "", null, null, List.of("http://out/a-4k.png"));
        AiGenerationCallDO b = start(task, "up-b", AiGenerationCallDO.TYPE_UPSCALE, 1, null);
        callMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<AiGenerationCallDO>()
                .eq(AiGenerationCallDO::getId, b.getId())
                .set(AiGenerationCallDO::getSourceUrl, "http://src/b.png"));
        callService.markFailed(b.getId(), null, "400");

        assertEquals("http://out/a-4k.png", callService.findReusableUpscaleUrl(task.getId(), "http://src/a.png"));
        assertNull(callService.findReusableUpscaleUrl(task.getId(), "http://src/b.png"));
        assertNull(callService.findReusableUpscaleUrl(task.getId(), "http://src/missing.png"));
    }

    @Test
    public void testMarkStartedOutcomeUnknownForUnknownTasks_onlyStartedCallsOfUnknownTasks() {
        AiGenerationTaskDO unknownTask = insertTask(AiGenerationStatusEnum.OUTCOME_UNKNOWN.getStatus(), 0);
        AiGenerationTaskDO runningTask = insertTask(AiGenerationStatusEnum.RUNNING.getStatus(), 0);
        AiGenerationCallDO startedOfUnknown = start(unknownTask, "m-1", AiGenerationCallDO.TYPE_IMAGE_GENERATION, 0, null);
        AiGenerationCallDO startedOfRunning = start(runningTask, "m-2", AiGenerationCallDO.TYPE_IMAGE_GENERATION, 0, null);
        AiGenerationCallDO succeededOfUnknown = start(unknownTask, "m-3", AiGenerationCallDO.TYPE_UPSCALE, 0, null);
        callService.markSucceeded(succeededOfUnknown.getId(), "", null, null, List.of("http://u/x.png"));

        int updated = callService.markStartedOutcomeUnknownForUnknownTasks("AI 生成超时 sk-timeoutsecret1");

        assertEquals(1, updated);
        AiGenerationCallDO synced = callMapper.selectById(startedOfUnknown.getId());
        assertEquals(AiGenerationCallDO.STATUS_OUTCOME_UNKNOWN, synced.getStatus());
        assertFalse(synced.getErrorMsg().contains("sk-timeoutsecret1"));
        assertTrue(synced.getErrorMsg().contains("超时"));
        assertEquals(AiGenerationCallDO.STATUS_STARTED,
                callMapper.selectById(startedOfRunning.getId()).getStatus());
        assertEquals(AiGenerationCallDO.STATUS_SUCCEEDED,
                callMapper.selectById(succeededOfUnknown.getId()).getStatus());
    }

    @Test
    public void testListByTaskId_ascendingAndScoped() {
        AiGenerationTaskDO task = insertTask(AiGenerationStatusEnum.RUNNING.getStatus(), 0);
        AiGenerationTaskDO other = insertTask(AiGenerationStatusEnum.RUNNING.getStatus(), 0);
        AiGenerationCallDO c1 = start(task, "l-1", AiGenerationCallDO.TYPE_IMAGE_GENERATION, 0, null);
        AiGenerationCallDO c2 = start(task, "l-2", AiGenerationCallDO.TYPE_UPSCALE, 0, null);
        start(other, "l-3", AiGenerationCallDO.TYPE_IMAGE_GENERATION, 0, null);

        List<AiGenerationCallDO> calls = callService.listByTaskId(task.getId());

        assertEquals(2, calls.size());
        assertEquals(c1.getId(), calls.get(0).getId());
        assertEquals(c2.getId(), calls.get(1).getId());
    }

    @Test
    public void testStartAssistCall_taskIdNull_typePromptAssistAndIdempotent() {
        AiGenerationCallService.AssistCallStart first = callService.startAssistCall("assist:req-1", "TongYi",
                "qwen-plus", Map.of("requirement", "海边白裙"));
        AiGenerationCallService.AssistCallStart duplicate = callService.startAssistCall("assist:req-1", "TongYi",
                "qwen-plus", Map.of("requirement", "other"));
        AiGenerationCallDO call = first.call();

        assertTrue(first.created());
        assertFalse(duplicate.created());
        assertEquals(call.getId(), duplicate.call().getId());
        assertEquals(1L, callMapper.selectCount());
        AiGenerationCallDO loaded = callMapper.selectById(call.getId());
        assertNull(loaded.getTaskId());
        assertNull(loaded.getPlanId());
        assertEquals(AiGenerationCallDO.TYPE_PROMPT_ASSIST, loaded.getCallType());
        assertEquals(AiGenerationCallDO.STATUS_STARTED, loaded.getStatus());
        assertEquals("TongYi", loaded.getProviderPlatform());
        assertEquals("qwen-plus", loaded.getProviderModel());
        assertTrue(loaded.getRequestSnapshot().contains("海边白裙"));
    }

}
