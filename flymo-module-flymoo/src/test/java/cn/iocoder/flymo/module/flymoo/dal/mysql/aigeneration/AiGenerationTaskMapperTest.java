package cn.iocoder.flymo.module.flymoo.dal.mysql.aigeneration;

import cn.iocoder.flymo.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenParamsDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationTaskDO;
import cn.iocoder.flymo.module.flymoo.enums.AiGenTypeEnum;
import cn.iocoder.flymo.module.flymoo.enums.AiGenerationStatusEnum;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AiGenerationTaskMapper} 的单元测试（H2 真实 DB）：条件 UPDATE 守卫 + JSON 列往返 + job 扫描
 */
public class AiGenerationTaskMapperTest extends BaseDbUnitTest {

    private static final Integer PENDING = AiGenerationStatusEnum.PENDING.getStatus();
    private static final Integer RUNNING = AiGenerationStatusEnum.RUNNING.getStatus();
    private static final Integer SUCCEEDED = AiGenerationStatusEnum.SUCCEEDED.getStatus();
    private static final Integer FAILED = AiGenerationStatusEnum.FAILED.getStatus();
    private static final Integer CANCELED = AiGenerationStatusEnum.CANCELED.getStatus();
    private static final Integer OUTCOME_UNKNOWN = AiGenerationStatusEnum.OUTCOME_UNKNOWN.getStatus();

    @Resource
    private AiGenerationTaskMapper taskMapper;

    private AiGenerationTaskDO insertTask(String requestId, Integer status, LocalDateTime nextPollTime) {
        return insertTask(requestId, status, nextPollTime, AiGenTypeEnum.IMAGE.getType(), 100L, "IMAGE_GENERATION");
    }

    private AiGenerationTaskDO insertTask(String requestId, Integer status, LocalDateTime nextPollTime,
                                          Integer genType, Long processId, String nodeCode) {
        AiGenParamsDTO params = new AiGenParamsDTO();
        params.setSizeTier("1K");
        params.setRatio("3:4");
        params.setCount(2);
        AiGenerationTaskDO task = AiGenerationTaskDO.builder()
                .processId(processId).nodeCode(nodeCode).styleId(7L)
                .genType(genType).modelId(66L)
                .params(params).refMaterialIds(List.of(11L, 12L))
                .promptId(0L).promptSnapshot("a white dress")
                .requestId(requestId).externalTaskId("")
                .status(status).errorMsg("").retryCount(0)
                .nextPollTime(nextPollTime)
                .build();
        taskMapper.insert(task);
        return task;
    }

    // ========== JSON 列往返 ==========

    @Test
    public void testInsert_jsonColumnsRoundTrip() {
        AiGenerationTaskDO task = insertTask("req-json", PENDING, LocalDateTime.now());

        AiGenerationTaskDO loaded = taskMapper.selectById(task.getId());
        assertNotNull(loaded.getParams());
        assertEquals("1K", loaded.getParams().getSizeTier());
        assertEquals("3:4", loaded.getParams().getRatio());
        assertEquals(2, loaded.getParams().getCount());
        assertEquals(List.of(11L, 12L), loaded.getRefMaterialIds());
        assertEquals(PENDING, loaded.getStatus());
        assertEquals(0L, loaded.getTenantId());
        assertNotNull(loaded.getCreateTime());
    }

    // ========== selectByRequestId / selectListByProcessAndNode ==========

    @Test
    public void testSelectByRequestId() {
        AiGenerationTaskDO task = insertTask("req-1", PENDING, LocalDateTime.now());

        assertEquals(task.getId(), taskMapper.selectByRequestId("req-1").getId());
        assertNull(taskMapper.selectByRequestId("req-absent"));
    }

    @Test
    public void testSelectListByProcessAndNode_orderByIdDesc() {
        AiGenerationTaskDO first = insertTask("req-a", PENDING, null, AiGenTypeEnum.IMAGE.getType(), 100L, "IMAGE_GENERATION");
        AiGenerationTaskDO second = insertTask("req-b", PENDING, null, AiGenTypeEnum.IMAGE.getType(), 100L, "IMAGE_GENERATION");
        insertTask("req-c", PENDING, null, AiGenTypeEnum.IMAGE.getType(), 100L, "RETOUCH");
        insertTask("req-d", PENDING, null, AiGenTypeEnum.IMAGE.getType(), 200L, "IMAGE_GENERATION");

        List<AiGenerationTaskDO> list = taskMapper.selectListByProcessAndNode(100L, "IMAGE_GENERATION");

        assertEquals(2, list.size());
        assertEquals(second.getId(), list.get(0).getId());
        assertEquals(first.getId(), list.get(1).getId());
    }

    // ========== casStatus ==========

    @Test
    public void testCasStatus_matchesOnce_secondCallLoses() {
        AiGenerationTaskDO task = insertTask("req-cas", PENDING, LocalDateTime.now());

        assertTrue(taskMapper.casStatus(task.getId(), PENDING, RUNNING));
        // 并发/重复投递：第二个调用者条件不命中，不执行
        assertFalse(taskMapper.casStatus(task.getId(), PENDING, RUNNING));

        assertEquals(RUNNING, taskMapper.selectById(task.getId()).getStatus());
    }

    @Test
    public void testCasStatus_wrongFromStatus_noUpdate() {
        AiGenerationTaskDO task = insertTask("req-cas2", SUCCEEDED, null);

        assertFalse(taskMapper.casStatus(task.getId(), PENDING, RUNNING));

        assertEquals(SUCCEEDED, taskMapper.selectById(task.getId()).getStatus());
    }

    // ========== revertToPending ==========

    @Test
    public void testRevertToPending_onlyFromRunning() {
        AiGenerationTaskDO task = insertTask("req-revert", RUNNING, null);
        LocalDateTime next = LocalDateTime.now().plusSeconds(30);

        assertTrue(taskMapper.revertToPending(task.getId(), next));

        AiGenerationTaskDO loaded = taskMapper.selectById(task.getId());
        assertEquals(PENDING, loaded.getStatus());
        assertNotNull(loaded.getNextPollTime());
    }

    @Test
    public void testRevertToPending_canceledNotResurrected() {
        AiGenerationTaskDO task = insertTask("req-revert2", CANCELED, null);

        assertFalse(taskMapper.revertToPending(task.getId(), LocalDateTime.now().plusSeconds(30)));

        assertEquals(CANCELED, taskMapper.selectById(task.getId()).getStatus());
    }

    // ========== updateSucceeded ==========

    @Test
    public void testUpdateSucceeded_writesJsonMaterialIds_onlyFromRunning() {
        AiGenerationTaskDO task = insertTask("req-ok", RUNNING, null);

        assertTrue(taskMapper.updateSucceeded(task.getId(), List.of(101L, 102L)));

        AiGenerationTaskDO loaded = taskMapper.selectById(task.getId());
        assertEquals(SUCCEEDED, loaded.getStatus());
        // JSON 列必须是数组而非 List#toString
        assertEquals(List.of(101L, 102L), loaded.getResultMaterialIds());
    }

    @Test
    public void testUpdateSucceeded_lateResultDiscardedWhenCanceled() {
        AiGenerationTaskDO task = insertTask("req-late", CANCELED, null);

        assertFalse(taskMapper.updateSucceeded(task.getId(), List.of(101L)));

        AiGenerationTaskDO loaded = taskMapper.selectById(task.getId());
        assertEquals(CANCELED, loaded.getStatus());
        assertNull(loaded.getResultMaterialIds());
    }

    // ========== markFailed ==========

    @Test
    public void testMarkFailed_onlyFromRunning() {
        AiGenerationTaskDO task = insertTask("req-fail", RUNNING, null);

        assertTrue(taskMapper.markFailed(task.getId(), "boom"));

        AiGenerationTaskDO loaded = taskMapper.selectById(task.getId());
        assertEquals(FAILED, loaded.getStatus());
        assertEquals("boom", loaded.getErrorMsg());
    }

    @Test
    public void testMarkFailed_canceledNotOverwritten() {
        AiGenerationTaskDO task = insertTask("req-fail2", CANCELED, null);

        assertFalse(taskMapper.markFailed(task.getId(), "boom"));

        assertEquals(CANCELED, taskMapper.selectById(task.getId()).getStatus());
    }

    // ========== retryToPending ==========

    @Test
    public void testRetryToPending_onlyFromFailed_swapsModelAndClearsError() {
        AiGenerationTaskDO task = insertTask("req-retry", FAILED, null);
        setColumn(task.getId(), AiGenerationTaskDO::getErrorMsg, "old failure");

        assertTrue(taskMapper.retryToPending(task.getId(), 88L));

        AiGenerationTaskDO loaded = taskMapper.selectById(task.getId());
        assertEquals(PENDING, loaded.getStatus());
        assertEquals(88L, loaded.getModelId());
        assertEquals("", loaded.getErrorMsg());
        assertEquals(1, loaded.getRetryCount());
        assertNotNull(loaded.getNextPollTime());
    }

    @Test
    public void testRetryToPending_keepsModelWhenNull() {
        AiGenerationTaskDO task = insertTask("req-retry2", FAILED, null);

        assertTrue(taskMapper.retryToPending(task.getId(), null));

        AiGenerationTaskDO loaded = taskMapper.selectById(task.getId());
        assertEquals(66L, loaded.getModelId());
        assertEquals(PENDING, loaded.getStatus());
    }

    @Test
    public void testRetryToPending_runningRejected() {
        AiGenerationTaskDO task = insertTask("req-retry3", RUNNING, null);

        assertFalse(taskMapper.retryToPending(task.getId(), null));

        assertEquals(RUNNING, taskMapper.selectById(task.getId()).getStatus());
    }

    // ========== cancel ==========

    @Test
    public void testCancel_pendingAndRunningAllowed() {
        AiGenerationTaskDO pending = insertTask("req-cancel1", PENDING, null);
        AiGenerationTaskDO running = insertTask("req-cancel2", RUNNING, null);

        assertTrue(taskMapper.cancel(pending.getId()));
        assertTrue(taskMapper.cancel(running.getId()));

        assertEquals(CANCELED, taskMapper.selectById(pending.getId()).getStatus());
        assertEquals(CANCELED, taskMapper.selectById(running.getId()).getStatus());
    }

    @Test
    public void testCancel_terminalStatesRejected() {
        for (Integer status : List.of(SUCCEEDED, FAILED, CANCELED)) {
            AiGenerationTaskDO task = insertTask("req-cancel-" + status, status, null);
            assertFalse(taskMapper.cancel(task.getId()), "status=" + status);
            assertEquals(status, taskMapper.selectById(task.getId()).getStatus());
        }
    }

    // ========== job 扫描 ==========

    @Test
    public void testSelectDueImagePending_onlyImagePendingDue() {
        LocalDateTime now = LocalDateTime.now();
        AiGenerationTaskDO due = insertTask("req-due", PENDING, now.minusSeconds(1));
        insertTask("req-future", PENDING, now.plusMinutes(5));
        insertTask("req-null-poll", PENDING, null);
        insertTask("req-running", RUNNING, now.minusSeconds(1));
        insertTask("req-video", PENDING, now.minusSeconds(1), AiGenTypeEnum.VIDEO.getType(), 100L, "VIDEO_PRODUCTION");

        List<AiGenerationTaskDO> list = taskMapper.selectDueImagePending(now, 20);

        assertEquals(1, list.size());
        assertEquals(due.getId(), list.get(0).getId());
    }

    @Test
    public void testSelectDueImagePending_respectsLimit() {
        LocalDateTime now = LocalDateTime.now();
        insertTask("req-l1", PENDING, now.minusSeconds(3));
        insertTask("req-l2", PENDING, now.minusSeconds(2));
        insertTask("req-l3", PENDING, now.minusSeconds(1));

        assertEquals(2, taskMapper.selectDueImagePending(now, 2).size());
    }

    @Test
    public void testFailTimeoutImage_onlyStaleImageRunning() {
        LocalDateTime now = LocalDateTime.now();
        AiGenerationTaskDO stale = insertTask("req-stale", RUNNING, null);
        setColumn(stale.getId(), AiGenerationTaskDO::getUpdateTime, now.minusMinutes(11));
        AiGenerationTaskDO fresh = insertTask("req-fresh", RUNNING, null);
        AiGenerationTaskDO pending = insertTask("req-pending-timeout", PENDING, null);
        setColumn(pending.getId(), AiGenerationTaskDO::getUpdateTime, now.minusMinutes(11));
        AiGenerationTaskDO video = insertTask("req-video-timeout", RUNNING, null,
                AiGenTypeEnum.VIDEO.getType(), 100L, "VIDEO_PRODUCTION");
        setColumn(video.getId(), AiGenerationTaskDO::getUpdateTime, now.minusMinutes(11));

        int failed = taskMapper.failTimeoutImage(now.minusMinutes(10), "AI 生成超时");

        assertEquals(1, failed);
        assertEquals(OUTCOME_UNKNOWN, taskMapper.selectById(stale.getId()).getStatus());
        assertEquals("AI 生成超时", taskMapper.selectById(stale.getId()).getErrorMsg());
        assertEquals(RUNNING, taskMapper.selectById(fresh.getId()).getStatus());
        assertEquals(PENDING, taskMapper.selectById(pending.getId()).getStatus());
        assertEquals(RUNNING, taskMapper.selectById(video.getId()).getStatus());
    }

    // ========== 010 视频：扫描 / 超时 / 提交落库 / 退避 ==========

    @Test
    public void testSelectDueVideoRunning_onlyVideoRunningDue() {
        LocalDateTime now = LocalDateTime.now();
        AiGenerationTaskDO due = insertTask("req-vdue", RUNNING, now.minusSeconds(1),
                AiGenTypeEnum.VIDEO.getType(), 100L, "VIDEO_PRODUCTION");
        insertTask("req-vfuture", RUNNING, now.plusMinutes(5), AiGenTypeEnum.VIDEO.getType(), 100L, "VIDEO_PRODUCTION");
        insertTask("req-vnull", RUNNING, null, AiGenTypeEnum.VIDEO.getType(), 100L, "VIDEO_PRODUCTION");
        insertTask("req-vpending", PENDING, now.minusSeconds(1), AiGenTypeEnum.VIDEO.getType(), 100L, "VIDEO_PRODUCTION");
        insertTask("req-idue", RUNNING, now.minusSeconds(1), AiGenTypeEnum.IMAGE.getType(), 100L, "IMAGE_GENERATION");

        List<AiGenerationTaskDO> list = taskMapper.selectDueVideoRunning(now, 50);

        assertEquals(1, list.size());
        assertEquals(due.getId(), list.get(0).getId());
    }

    @Test
    public void testSelectDueVideoRunning_respectsLimit() {
        LocalDateTime now = LocalDateTime.now();
        insertTask("req-vl1", RUNNING, now.minusSeconds(3), AiGenTypeEnum.VIDEO.getType(), 100L, "VIDEO_PRODUCTION");
        insertTask("req-vl2", RUNNING, now.minusSeconds(2), AiGenTypeEnum.VIDEO.getType(), 100L, "VIDEO_PRODUCTION");
        insertTask("req-vl3", RUNNING, now.minusSeconds(1), AiGenTypeEnum.VIDEO.getType(), 100L, "VIDEO_PRODUCTION");

        assertEquals(2, taskMapper.selectDueVideoRunning(now, 2).size());
    }

    @Test
    public void testFailTimeoutVideo_onlyStaleVideoRunning() {
        LocalDateTime now = LocalDateTime.now();
        AiGenerationTaskDO stale = insertTask("req-vstale", RUNNING, null,
                AiGenTypeEnum.VIDEO.getType(), 100L, "VIDEO_PRODUCTION");
        setColumn(stale.getId(), AiGenerationTaskDO::getCreateTime, now.minusMinutes(31));
        // 最近刚轮询过（update_time 很新）也不能重置视频总超时
        setColumn(stale.getId(), AiGenerationTaskDO::getUpdateTime, now.minusSeconds(1));
        AiGenerationTaskDO fresh = insertTask("req-vfresh", RUNNING, null,
                AiGenTypeEnum.VIDEO.getType(), 100L, "VIDEO_PRODUCTION");
        setColumn(fresh.getId(), AiGenerationTaskDO::getUpdateTime, now.minusMinutes(31));
        AiGenerationTaskDO pending = insertTask("req-vpending-timeout", PENDING, null,
                AiGenTypeEnum.VIDEO.getType(), 100L, "VIDEO_PRODUCTION");
        setColumn(pending.getId(), AiGenerationTaskDO::getCreateTime, now.minusMinutes(31));
        AiGenerationTaskDO image = insertTask("req-istale", RUNNING, null,
                AiGenTypeEnum.IMAGE.getType(), 100L, "IMAGE_GENERATION");
        setColumn(image.getId(), AiGenerationTaskDO::getCreateTime, now.minusMinutes(31));

        int failed = taskMapper.failTimeoutVideo(now.minusMinutes(30), "AI 生成超时");

        assertEquals(1, failed);
        assertEquals(OUTCOME_UNKNOWN, taskMapper.selectById(stale.getId()).getStatus());
        assertEquals("AI 生成超时", taskMapper.selectById(stale.getId()).getErrorMsg());
        assertEquals(RUNNING, taskMapper.selectById(fresh.getId()).getStatus());
        assertEquals(PENDING, taskMapper.selectById(pending.getId()).getStatus());
        assertEquals(RUNNING, taskMapper.selectById(image.getId()).getStatus());
    }

    @Test
    public void testUpdateSubmitted_onlyRunning_writesExternalIdAndPoll_staysRunning() {
        AiGenerationTaskDO task = insertTask("req-vsubmit", RUNNING, null,
                AiGenTypeEnum.VIDEO.getType(), 100L, "VIDEO_PRODUCTION");
        LocalDateTime next = LocalDateTime.now().plusSeconds(30);

        assertTrue(taskMapper.updateSubmitted(task.getId(), "ext-1", next));

        AiGenerationTaskDO loaded = taskMapper.selectById(task.getId());
        assertEquals(RUNNING, loaded.getStatus());
        assertEquals("ext-1", loaded.getExternalTaskId());
        assertNotNull(loaded.getNextPollTime());
    }

    @Test
    public void testUpdateSubmitted_canceledRejected() {
        AiGenerationTaskDO task = insertTask("req-vsubmit-cancel", CANCELED, null,
                AiGenTypeEnum.VIDEO.getType(), 100L, "VIDEO_PRODUCTION");

        assertFalse(taskMapper.updateSubmitted(task.getId(), "ext-1", LocalDateTime.now().plusSeconds(30)));

        AiGenerationTaskDO loaded = taskMapper.selectById(task.getId());
        assertEquals(CANCELED, loaded.getStatus());
        assertEquals("", loaded.getExternalTaskId());
    }

    @Test
    public void testUpdateSubmitted_pendingRejected() {
        AiGenerationTaskDO task = insertTask("req-vsubmit-pending", PENDING, null,
                AiGenTypeEnum.VIDEO.getType(), 100L, "VIDEO_PRODUCTION");

        assertFalse(taskMapper.updateSubmitted(task.getId(), "ext-1", LocalDateTime.now().plusSeconds(30)));

        assertEquals(PENDING, taskMapper.selectById(task.getId()).getStatus());
    }

    @Test
    public void testScheduleNextPoll_onlyRunning_updatesPollKeepsStatus() {
        AiGenerationTaskDO task = insertTask("req-vpoll", RUNNING, null,
                AiGenTypeEnum.VIDEO.getType(), 100L, "VIDEO_PRODUCTION");
        LocalDateTime next = LocalDateTime.now().plusSeconds(120);

        assertTrue(taskMapper.scheduleNextPoll(task.getId(), next));

        AiGenerationTaskDO loaded = taskMapper.selectById(task.getId());
        assertEquals(RUNNING, loaded.getStatus());
        assertNotNull(loaded.getNextPollTime());
    }

    @Test
    public void testScheduleNextPoll_terminalRejected() {
        for (Integer status : List.of(SUCCEEDED, FAILED, CANCELED)) {
            AiGenerationTaskDO task = insertTask("req-vpoll-" + status, status, null,
                    AiGenTypeEnum.VIDEO.getType(), 100L, "VIDEO_PRODUCTION");

            assertFalse(taskMapper.scheduleNextPoll(task.getId(), LocalDateTime.now().plusSeconds(120)),
                    "status=" + status);
            assertEquals(status, taskMapper.selectById(task.getId()).getStatus());
        }
    }

    /**
     * 绕过 Service 直接改单列：构造「陈旧 update_time」等 DB 侧前置条件
     */
    private void setColumn(Long id, SFunction<AiGenerationTaskDO, ?> column, Object value) {
        taskMapper.update(null, new LambdaUpdateWrapper<AiGenerationTaskDO>()
                .eq(AiGenerationTaskDO::getId, id)
                .set(column, value));
    }

}