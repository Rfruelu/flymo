package cn.iocoder.flymo.module.flymoo.dal.mysql.task;

import cn.iocoder.flymo.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.flymo.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.task.LaunchNodePlanDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;

@Mapper
public interface LaunchNodePlanMapper extends BaseMapperX<LaunchNodePlanDO> {

    default LaunchNodePlanDO selectByProcessAndNode(Long processId, String nodeCode) {
        return selectOne(new LambdaQueryWrapperX<LaunchNodePlanDO>()
                .eq(LaunchNodePlanDO::getProcessId, processId)
                .eq(LaunchNodePlanDO::getNodeCode, nodeCode));
    }

    default List<LaunchNodePlanDO> selectListByProcessId(Long processId) {
        return selectList(new LambdaQueryWrapperX<LaunchNodePlanDO>()
                .eq(LaunchNodePlanDO::getProcessId, processId));
    }

    default List<LaunchNodePlanDO> selectListByProcessIds(Collection<Long> processIds) {
        return selectList(new LambdaQueryWrapperX<LaunchNodePlanDO>()
                .in(LaunchNodePlanDO::getProcessId, processIds));
    }

    /**
     * 按唯一键（流程+节点）upsert：同键覆盖，null 字段不覆盖已有值
     */
    default void upsert(LaunchNodePlanDO plan) {
        LaunchNodePlanDO existing = selectByProcessAndNode(plan.getProcessId(), plan.getNodeCode());
        if (existing == null) {
            insert(plan);
        } else {
            plan.setId(existing.getId());
            updateById(plan);
        }
    }

}