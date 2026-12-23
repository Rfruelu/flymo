package cn.iocoder.flymo.module.flymoo.service.task;

import cn.iocoder.flymo.framework.common.util.object.BeanUtils;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.NodePlanRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.NodePlanSaveReqDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.task.LaunchNodePlanDO;
import cn.iocoder.flymo.module.flymoo.dal.mysql.task.LaunchNodePlanMapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.List;

/**
 * 上新节点计划 Service 实现类
 */
@Service
@Validated
public class LaunchNodePlanServiceImpl implements LaunchNodePlanService {

    @Resource
    private LaunchNodePlanMapper launchNodePlanMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void saveNodePlans(NodePlanSaveReqDTO req) {
        req.getPlans().forEach(item -> launchNodePlanMapper.upsert(LaunchNodePlanDO.builder()
                .processId(req.getProcessId())
                .nodeCode(item.getNodeCode())
                .planStartTime(item.getPlanStartTime())
                .planEndTime(item.getPlanEndTime())
                .planDuration(item.getPlanDuration())
                .build()));
    }

    @Override
    public List<NodePlanRespDTO> getNodePlanList(Long processId) {
        return BeanUtils.toBean(launchNodePlanMapper.selectListByProcessId(processId), NodePlanRespDTO.class);
    }

}