package cn.iocoder.flymo.module.flymoo.listener;

import cn.iocoder.flymo.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.flymo.module.bpm.api.event.BpmProcessInstanceStatusEvent;
import cn.iocoder.flymo.module.bpm.enums.task.BpmProcessInstanceStatusEnum;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.process.LaunchProcessDO;
import cn.iocoder.flymo.module.flymoo.dal.mysql.process.LaunchProcessMapper;
import cn.iocoder.flymo.module.flymoo.enums.LaunchProcessStatusEnum;
import cn.iocoder.flymo.module.flymoo.enums.NodeCodeConstants;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * {@link LaunchProcessStatusListener} 的单元测试
 */
@Import(LaunchProcessStatusListener.class)
public class LaunchProcessStatusListenerTest extends BaseDbUnitTest {

    @Resource
    private LaunchProcessStatusListener listener;

    @Resource
    private LaunchProcessMapper processMapper;

    private LaunchProcessDO insertRunningProcess(String processInstanceId) {
        LaunchProcessDO process = LaunchProcessDO.builder()
                .processInstanceId(processInstanceId).businessKey("BK-" + processInstanceId)
                .developYear("2026").season("夏").mainPlatform("TAOBAO").keyStyle(false)
                .status(LaunchProcessStatusEnum.RUNNING.getStatus())
                .sampleDeliveryStartTime(LocalDateTime.now()).build();
        processMapper.insert(process);
        return process;
    }

    private BpmProcessInstanceStatusEvent buildEvent(String processInstanceId, Integer status) {
        BpmProcessInstanceStatusEvent event = new BpmProcessInstanceStatusEvent(this);
        event.setId(processInstanceId);
        event.setProcessDefinitionKey(NodeCodeConstants.PROCESS_DEFINITION_KEY);
        event.setStatus(status);
        event.setBusinessKey("BK-" + processInstanceId);
        return event;
    }

    @Test
    public void testOnEvent_approve_completed() {
        LaunchProcessDO process = insertRunningProcess("pi-1");

        listener.onApplicationEvent(buildEvent("pi-1", BpmProcessInstanceStatusEnum.APPROVE.getStatus()));

        assertEquals(LaunchProcessStatusEnum.COMPLETED.getStatus(),
                processMapper.selectById(process.getId()).getStatus());
    }

    @Test
    public void testOnEvent_reject_completed() {
        LaunchProcessDO process = insertRunningProcess("pi-2");

        listener.onApplicationEvent(buildEvent("pi-2", BpmProcessInstanceStatusEnum.REJECT.getStatus()));

        assertEquals(LaunchProcessStatusEnum.COMPLETED.getStatus(),
                processMapper.selectById(process.getId()).getStatus());
    }

    @Test
    public void testOnEvent_cancel_completed() {
        LaunchProcessDO process = insertRunningProcess("pi-3");

        listener.onApplicationEvent(buildEvent("pi-3", BpmProcessInstanceStatusEnum.CANCEL.getStatus()));

        assertEquals(LaunchProcessStatusEnum.COMPLETED.getStatus(),
                processMapper.selectById(process.getId()).getStatus());
    }

    @Test
    public void testOnEvent_running_noChange() {
        LaunchProcessDO process = insertRunningProcess("pi-4");

        listener.onApplicationEvent(buildEvent("pi-4", BpmProcessInstanceStatusEnum.RUNNING.getStatus()));

        assertEquals(LaunchProcessStatusEnum.RUNNING.getStatus(),
                processMapper.selectById(process.getId()).getStatus());
    }

    @Test
    public void testOnEvent_otherProcessDefinitionKey_ignored() {
        LaunchProcessDO process = insertRunningProcess("pi-5");
        BpmProcessInstanceStatusEvent event = buildEvent("pi-5", BpmProcessInstanceStatusEnum.APPROVE.getStatus());
        event.setProcessDefinitionKey("other_process");

        listener.onApplicationEvent(event);

        assertEquals(LaunchProcessStatusEnum.RUNNING.getStatus(),
                processMapper.selectById(process.getId()).getStatus());
    }

    @Test
    public void testOnEvent_processNotExists_noop() {
        listener.onApplicationEvent(buildEvent("pi-unknown", BpmProcessInstanceStatusEnum.APPROVE.getStatus()));

        assertEquals(0, processMapper.selectCount());
    }

}