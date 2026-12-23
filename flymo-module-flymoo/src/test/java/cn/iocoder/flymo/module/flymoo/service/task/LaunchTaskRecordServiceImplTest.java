package cn.iocoder.flymo.module.flymoo.service.task;

import cn.iocoder.flymo.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.CompleteTaskReqDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.task.LaunchTaskRecordDO;
import cn.iocoder.flymo.module.flymoo.dal.mysql.task.LaunchTaskRecordMapper;
import cn.iocoder.flymo.module.flymoo.enums.NodeCodeConstants;
import cn.iocoder.flymo.module.flymoo.enums.NodeDecisionConstants;
import jakarta.annotation.Resource;
import org.flowable.task.api.Task;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * {@link LaunchTaskRecordServiceImpl} 的单元测试
 */
@Import(LaunchTaskRecordServiceImpl.class)
public class LaunchTaskRecordServiceImplTest extends BaseDbUnitTest {

    @Resource
    private LaunchTaskRecordServiceImpl recordService;

    @Resource
    private LaunchTaskRecordMapper recordMapper;

    @Test
    public void testSaveRecord() {
        Task task = mock(Task.class);
        when(task.getId()).thenReturn("task-1");
        when(task.getFormKey()).thenReturn(NodeCodeConstants.SAMPLE_DELIVERY);
        CompleteTaskReqDTO req = new CompleteTaskReqDTO();
        req.setTaskId("task-1");
        req.setDecision(NodeDecisionConstants.APPROVE);
        req.setComment("同意");
        req.setFormData(Map.of("remark", "首次提交"));

        recordService.saveRecord(1L, 100L, task, req);

        List<LaunchTaskRecordDO> records = recordMapper.selectListByProcessIdAndNodeCode(
                100L, NodeCodeConstants.SAMPLE_DELIVERY);
        assertEquals(1, records.size());
        LaunchTaskRecordDO record = records.get(0);
        assertEquals("task-1", record.getTaskId());
        assertEquals(100L, record.getProcessId());
        assertEquals(NodeCodeConstants.SAMPLE_DELIVERY, record.getNodeCode());
        assertEquals(1L, record.getOperatorId());
        assertEquals(NodeDecisionConstants.APPROVE, record.getDecision());
        assertEquals("同意", record.getComment());
        assertEquals(Map.of("remark", "首次提交"), record.getFormData());
    }

}