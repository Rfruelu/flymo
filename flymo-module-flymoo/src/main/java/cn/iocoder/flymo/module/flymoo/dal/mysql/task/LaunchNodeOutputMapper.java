package cn.iocoder.flymo.module.flymoo.dal.mysql.task;

import cn.iocoder.flymo.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.flymo.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.task.LaunchNodeOutputDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;

@Mapper
public interface LaunchNodeOutputMapper extends BaseMapperX<LaunchNodeOutputDO> {

    default LaunchNodeOutputDO selectByUnique(Long processId, String nodeCode, Long styleId, String outputCode) {
        return selectOne(new LambdaQueryWrapperX<LaunchNodeOutputDO>()
                .eq(LaunchNodeOutputDO::getProcessId, processId)
                .eq(LaunchNodeOutputDO::getNodeCode, nodeCode)
                .eq(LaunchNodeOutputDO::getStyleId, styleId)
                .eq(LaunchNodeOutputDO::getOutputCode, outputCode));
    }

    default List<LaunchNodeOutputDO> selectListByProcessAndNode(Long processId, String nodeCode) {
        return selectList(new LambdaQueryWrapperX<LaunchNodeOutputDO>()
                .eq(LaunchNodeOutputDO::getProcessId, processId)
                .eq(LaunchNodeOutputDO::getNodeCode, nodeCode));
    }

    default List<LaunchNodeOutputDO> selectListByProcessIds(Collection<Long> processIds) {
        if (processIds == null || processIds.isEmpty()) {
            return List.of();
        }
        return selectList(new LambdaQueryWrapperX<LaunchNodeOutputDO>()
                .in(LaunchNodeOutputDO::getProcessId, processIds)
                .orderByAsc(LaunchNodeOutputDO::getId));
    }

    default List<LaunchNodeOutputDO> selectListByProcessIdOrderById(Long processId) {
        return selectList(new LambdaQueryWrapperX<LaunchNodeOutputDO>()
                .eq(LaunchNodeOutputDO::getProcessId, processId)
                .orderByAsc(LaunchNodeOutputDO::getId));
    }

    /**
     * 按唯一键（流程+节点+款式+输出编码）upsert：同键覆盖，重做刷新输出
     */
    default void upsert(LaunchNodeOutputDO output) {
        LaunchNodeOutputDO existing = selectByUnique(output.getProcessId(), output.getNodeCode(),
                output.getStyleId(), output.getOutputCode());
        if (existing == null) {
            insert(output);
        } else {
            output.setId(existing.getId());
            updateById(output);
        }
    }

}