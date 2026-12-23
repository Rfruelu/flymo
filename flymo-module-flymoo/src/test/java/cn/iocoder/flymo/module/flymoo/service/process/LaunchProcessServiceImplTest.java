package cn.iocoder.flymo.module.flymoo.service.process;

import cn.iocoder.flymo.framework.common.pojo.PageResult;
import cn.iocoder.flymo.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.flymo.module.bpm.api.task.dto.BpmProcessInstanceCreateReqDTO;
import cn.iocoder.flymo.module.bpm.service.task.BpmProcessInstanceService;
import cn.iocoder.flymo.module.flymoo.controller.admin.process.vo.LaunchProcessCreateReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.process.vo.LaunchProcessPageReqVO;
import cn.iocoder.flymo.module.flymoo.controller.admin.process.vo.LaunchTargetDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.process.LaunchProcessDO;
import cn.iocoder.flymo.module.flymoo.dal.mysql.process.LaunchProcessMapper;
import cn.iocoder.flymo.module.flymoo.enums.LaunchProcessStatusEnum;
import cn.iocoder.flymo.module.flymoo.enums.NodeCodeConstants;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static cn.iocoder.flymo.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.LAUNCH_PROCESS_ASSIGNEE_KEY_INVALID;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.LAUNCH_PROCESS_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link LaunchProcessServiceImpl} 的单元测试
 */
@Import(LaunchProcessServiceImpl.class)
public class LaunchProcessServiceImplTest extends BaseDbUnitTest {

    @Resource
    private LaunchProcessServiceImpl processService;

    @Resource
    private LaunchProcessMapper processMapper;

    @MockitoBean
    private BpmProcessInstanceService processInstanceService;

    private LaunchProcessCreateReqDTO buildCreateReq() {
        LaunchProcessCreateReqDTO req = new LaunchProcessCreateReqDTO();
        req.setBusinessKey("BK-2026-001");
        req.setDevelopYear("2026");
        req.setSeason("夏");
        req.setMainPlatform("TAOBAO");
        req.setKeyStyle(false);
        req.setSampleDeliveryStartTime(LocalDateTime.of(2026, 11, 20, 10, 0));
        req.setAssignees(Map.of("sampleDeliveryAssignee", "2"));
        req.setStylingPlanReviewerIds(List.of(3L, 4L));
        req.setPageReviewerIds(List.of(5L));
        LaunchTargetDTO target = new LaunchTargetDTO();
        target.setPlatformCode("TAOBAO");
        target.setAssignee(6L);
        target.setDeadline(LocalDateTime.of(2026, 12, 1, 0, 0));
        req.setLaunchTargets(List.of(target));
        req.setNeedStillImageColorCorrection(true);
        req.setNeedVideoScriptProduction(false);
        return req;
    }

    @Test
    public void testCreate_success() {
        LaunchProcessCreateReqDTO req = buildCreateReq();
        when(processInstanceService.createProcessInstance(eq(1L), any(BpmProcessInstanceCreateReqDTO.class))).thenReturn("pi-1");

        Long id = processService.create(1L, req);

        // 断言业务主表：RUNNING + 流程实例 ID 回写
        LaunchProcessDO process = processMapper.selectById(id);
        assertEquals(LaunchProcessStatusEnum.RUNNING.getStatus(), process.getStatus());
        assertEquals("pi-1", process.getProcessInstanceId());
        assertEquals("BK-2026-001", process.getBusinessKey());
        assertEquals("2026", process.getDevelopYear());
        assertEquals("夏", process.getSeason());
        assertEquals("TAOBAO", process.getMainPlatform());
        assertEquals(false, process.getKeyStyle());
        assertEquals(req.getSampleDeliveryStartTime(), process.getSampleDeliveryStartTime());
        // 断言 BPM 发起参数
        ArgumentCaptor<BpmProcessInstanceCreateReqDTO> captor = ArgumentCaptor.forClass(BpmProcessInstanceCreateReqDTO.class);
        verify(processInstanceService).createProcessInstance(eq(1L), captor.capture());
        BpmProcessInstanceCreateReqDTO bpmReq = captor.getValue();
        assertEquals(NodeCodeConstants.PROCESS_DEFINITION_KEY, bpmReq.getProcessDefinitionKey());
        assertEquals("BK-2026-001", bpmReq.getBusinessKey());
        Map<String, Object> variables = bpmReq.getVariables();
        assertEquals(id, variables.get(NodeCodeConstants.VAR_PROCESS_ID));
        assertEquals(req.getSampleDeliveryStartTime(), variables.get(NodeCodeConstants.VAR_SAMPLE_DELIVERY_START_TIME));
        assertEquals("2", variables.get("sampleDeliveryAssignee"));
        assertEquals(List.of(3L, 4L), variables.get("stylingPlanReviewerIds"));
        assertEquals(List.of(5L), variables.get("pageReviewerIds"));
        assertEquals(List.of(6L), variables.get("productLaunchAssigneeIds"));
        assertEquals(true, variables.get("needStillImageColorCorrection"));
        assertEquals(false, variables.get("needVideoScriptProduction"));
        assertTrue(variables.get("launchTargets") instanceof List);
        assertEquals(1, ((List<?>) variables.get("launchTargets")).size());
    }

    @Test
    public void testCreate_reservedAssigneeKey_rejectedBeforeBpmStart() {
        LaunchProcessCreateReqDTO req = buildCreateReq();
        req.setAssignees(Map.of(NodeCodeConstants.VAR_PROCESS_ID, "999"));

        assertServiceException(() -> processService.create(1L, req),
                LAUNCH_PROCESS_ASSIGNEE_KEY_INVALID, NodeCodeConstants.VAR_PROCESS_ID);

        verify(processInstanceService, never()).createProcessInstance(any(), any(BpmProcessInstanceCreateReqDTO.class));
        assertEquals(0, processMapper.selectCount());
    }

    @Test
    public void testBusinessKeyUniqueIndex_isTenantScoped() {
        LaunchProcessDO first = LaunchProcessDO.builder()
                .businessKey("BK-SHARED").developYear("2026").season("夏").mainPlatform("TAOBAO")
                .keyStyle(false).status(LaunchProcessStatusEnum.RUNNING.getStatus())
                .sampleDeliveryStartTime(LocalDateTime.now()).build();
        first.setTenantId(1L);
        processMapper.insert(first);
        LaunchProcessDO second = LaunchProcessDO.builder()
                .businessKey("BK-SHARED").developYear("2026").season("夏").mainPlatform("TAOBAO")
                .keyStyle(false).status(LaunchProcessStatusEnum.RUNNING.getStatus())
                .sampleDeliveryStartTime(LocalDateTime.now()).build();
        second.setTenantId(2L);
        processMapper.insert(second);

        assertEquals(2L, processMapper.selectCount());
        assertEquals(1L, processMapper.selectById(first.getId()).getTenantId());
        assertEquals(2L, processMapper.selectById(second.getId()).getTenantId());
    }

    @Test
    public void testCreate_duplicateBusinessKey_returnsExistingId() {
        LaunchProcessDO existing = LaunchProcessDO.builder()
                .businessKey("BK-2026-001").developYear("2026").season("夏").mainPlatform("TAOBAO")
                .keyStyle(false).status(LaunchProcessStatusEnum.RUNNING.getStatus())
                .sampleDeliveryStartTime(LocalDateTime.now()).processInstanceId("pi-old").build();
        processMapper.insert(existing);

        Long id = processService.create(1L, buildCreateReq());

        assertEquals(existing.getId(), id);
        verify(processInstanceService, never()).createProcessInstance(any(), any(BpmProcessInstanceCreateReqDTO.class));
        assertEquals(1, processMapper.selectCount());
    }

    @Test
    public void testCreate_processInstanceFails_rollback() {
        when(processInstanceService.createProcessInstance(eq(1L), any(BpmProcessInstanceCreateReqDTO.class)))
                .thenThrow(new IllegalStateException("流程启动失败"));

        assertThrows(IllegalStateException.class, () -> processService.create(1L, buildCreateReq()));

        assertEquals(0, processMapper.selectCount());
    }

    @Test
    public void testGetProcess_success() {
        LaunchProcessDO process = LaunchProcessDO.builder()
                .businessKey("BK-1").developYear("2026").season("夏").mainPlatform("TAOBAO")
                .keyStyle(false).status(LaunchProcessStatusEnum.RUNNING.getStatus())
                .sampleDeliveryStartTime(LocalDateTime.now()).build();
        processMapper.insert(process);

        assertEquals(process.getId(), processService.getProcess(process.getId()).getId());
    }

    @Test
    public void testGetProcess_notExists() {
        assertServiceException(() -> processService.getProcess(999L), LAUNCH_PROCESS_NOT_EXISTS);
    }

    @Test
    public void testGetProcessPage() {
        LaunchProcessDO process1 = LaunchProcessDO.builder()
                .businessKey("BK-1").developYear("2026").season("夏").mainPlatform("TAOBAO")
                .keyStyle(false).status(LaunchProcessStatusEnum.RUNNING.getStatus())
                .sampleDeliveryStartTime(LocalDateTime.now()).build();
        LaunchProcessDO process2 = LaunchProcessDO.builder()
                .businessKey("BK-2").developYear("2027").season("秋").mainPlatform("DOUYIN")
                .keyStyle(true).status(LaunchProcessStatusEnum.COMPLETED.getStatus())
                .sampleDeliveryStartTime(LocalDateTime.now()).build();
        processMapper.insert(process1);
        processMapper.insert(process2);

        LaunchProcessPageReqVO req = new LaunchProcessPageReqVO();
        req.setDevelopYear("2026");
        PageResult<LaunchProcessDO> page = processService.getProcessPage(req);
        assertEquals(1, page.getTotal());
        assertEquals("BK-1", page.getList().get(0).getBusinessKey());

        req = new LaunchProcessPageReqVO();
        req.setStatus(LaunchProcessStatusEnum.COMPLETED.getStatus());
        page = processService.getProcessPage(req);
        assertEquals(1, page.getTotal());
        assertEquals("BK-2", page.getList().get(0).getBusinessKey());
    }

}