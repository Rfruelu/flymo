package cn.iocoder.flymo.module.flymoo.service.task;

import cn.iocoder.flymo.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.NodePlanRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.NodePlanSaveReqDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.task.LaunchNodePlanDO;
import cn.iocoder.flymo.module.flymoo.dal.mysql.task.LaunchNodePlanMapper;
import cn.iocoder.flymo.module.flymoo.enums.NodeCodeConstants;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link LaunchNodePlanServiceImpl} 的单元测试（H2）：保存幂等 upsert、多节点、列表读取
 */
@Import(LaunchNodePlanServiceImpl.class)
public class LaunchNodePlanServiceImplTest extends BaseDbUnitTest {

    @Resource
    private LaunchNodePlanServiceImpl nodePlanService;

    @Resource
    private LaunchNodePlanMapper nodePlanMapper;

    private NodePlanSaveReqDTO buildSaveReq(Long processId, String nodeCode,
                                            LocalDateTime start, LocalDateTime end, Integer duration) {
        NodePlanSaveReqDTO req = new NodePlanSaveReqDTO();
        req.setProcessId(processId);
        NodePlanSaveReqDTO.NodePlanItemDTO item = new NodePlanSaveReqDTO.NodePlanItemDTO();
        item.setNodeCode(nodeCode);
        item.setPlanStartTime(start);
        item.setPlanEndTime(end);
        item.setPlanDuration(duration);
        req.setPlans(List.of(item));
        return req;
    }

    @Test
    public void testSaveNodePlans_idempotentUpsert() {
        LocalDateTime start = LocalDateTime.of(2026, 11, 20, 10, 0);
        LocalDateTime end = LocalDateTime.of(2026, 11, 22, 18, 0);
        nodePlanService.saveNodePlans(buildSaveReq(100L, NodeCodeConstants.SAMPLE_DELIVERY, start, end, 120));

        // 同键再次保存：不新增行，字段覆盖更新
        LocalDateTime newEnd = LocalDateTime.of(2026, 11, 25, 18, 0);
        nodePlanService.saveNodePlans(buildSaveReq(100L, NodeCodeConstants.SAMPLE_DELIVERY, start, newEnd, 240));

        List<LaunchNodePlanDO> plans = nodePlanMapper.selectListByProcessId(100L);
        assertEquals(1, plans.size());
        LaunchNodePlanDO plan = plans.get(0);
        assertEquals(NodeCodeConstants.SAMPLE_DELIVERY, plan.getNodeCode());
        assertEquals(start, plan.getPlanStartTime());
        assertEquals(newEnd, plan.getPlanEndTime());
        assertEquals(240, plan.getPlanDuration());
    }

    @Test
    public void testSaveNodePlans_multipleNodesAndList() {
        NodePlanSaveReqDTO req = new NodePlanSaveReqDTO();
        req.setProcessId(100L);
        NodePlanSaveReqDTO.NodePlanItemDTO first = new NodePlanSaveReqDTO.NodePlanItemDTO();
        first.setNodeCode(NodeCodeConstants.SAMPLE_DELIVERY);
        first.setPlanStartTime(LocalDateTime.of(2026, 11, 20, 10, 0));
        first.setPlanEndTime(LocalDateTime.of(2026, 11, 22, 18, 0));
        first.setPlanDuration(120);
        NodePlanSaveReqDTO.NodePlanItemDTO second = new NodePlanSaveReqDTO.NodePlanItemDTO();
        second.setNodeCode(NodeCodeConstants.CONFIRM_SAMPLE);
        second.setPlanEndTime(LocalDateTime.of(2026, 11, 23, 18, 0));
        req.setPlans(List.of(first, second));
        nodePlanService.saveNodePlans(req);

        assertEquals(2, nodePlanMapper.selectListByProcessId(100L).size());
        List<NodePlanRespDTO> list = nodePlanService.getNodePlanList(100L);
        assertEquals(2, list.size());
        NodePlanRespDTO confirm = list.stream()
                .filter(item -> NodeCodeConstants.CONFIRM_SAMPLE.equals(item.getNodeCode()))
                .findFirst().orElseThrow();
        assertEquals(100L, confirm.getProcessId());
        assertEquals(LocalDateTime.of(2026, 11, 23, 18, 0), confirm.getPlanEndTime());

        assertTrue(nodePlanService.getNodePlanList(999L).isEmpty());
    }

    @Test
    public void testSaveNodePlans_nullFieldsKeepDefaultsAndExisting() {
        // 仅 nodeCode：start/end 走库默认值，duration 默认 0
        NodePlanSaveReqDTO req = new NodePlanSaveReqDTO();
        req.setProcessId(100L);
        NodePlanSaveReqDTO.NodePlanItemDTO item = new NodePlanSaveReqDTO.NodePlanItemDTO();
        item.setNodeCode(NodeCodeConstants.SAMPLE_DELIVERY);
        req.setPlans(List.of(item));
        nodePlanService.saveNodePlans(req);

        LaunchNodePlanDO plan = nodePlanMapper.selectByProcessAndNode(100L, NodeCodeConstants.SAMPLE_DELIVERY);
        assertNotNull(plan);
        assertNotNull(plan.getPlanStartTime());
        assertNotNull(plan.getPlanEndTime());
        assertEquals(0, plan.getPlanDuration());

        // 仅更新 end：null 字段不覆盖已有值
        LocalDateTime end = LocalDateTime.of(2026, 12, 1, 0, 0);
        nodePlanService.saveNodePlans(buildSaveReq(100L, NodeCodeConstants.SAMPLE_DELIVERY, null, end, null));
        LaunchNodePlanDO updated = nodePlanMapper.selectByProcessAndNode(100L, NodeCodeConstants.SAMPLE_DELIVERY);
        assertEquals(plan.getPlanStartTime(), updated.getPlanStartTime());
        assertEquals(end, updated.getPlanEndTime());
        assertEquals(0, updated.getPlanDuration());
    }

}