package cn.iocoder.flymo.module.flymoo.service.task;

import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.NodePlanRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.NodePlanSaveReqDTO;
import jakarta.validation.Valid;

import java.util.List;

/**
 * 上新节点计划 Service 接口
 */
public interface LaunchNodePlanService {

    /**
     * 保存节点计划，按（processId, nodeCode）唯一键幂等 upsert
     */
    void saveNodePlans(@Valid NodePlanSaveReqDTO req);

    /**
     * 获得流程的节点计划列表
     */
    List<NodePlanRespDTO> getNodePlanList(Long processId);

}