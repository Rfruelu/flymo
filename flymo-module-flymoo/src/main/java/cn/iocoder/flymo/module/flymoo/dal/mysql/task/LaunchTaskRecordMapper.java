package cn.iocoder.flymo.module.flymoo.dal.mysql.task;

import cn.iocoder.flymo.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.flymo.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.task.LaunchTaskRecordDO;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

@Mapper
public interface LaunchTaskRecordMapper extends BaseMapperX<LaunchTaskRecordDO> {

    default List<LaunchTaskRecordDO> selectListByProcessIdAndNodeCode(Long processId, String nodeCode) {
        return selectList(LaunchTaskRecordDO::getProcessId, processId,
                LaunchTaskRecordDO::getNodeCode, nodeCode);
    }

    default LaunchTaskRecordDO selectLatestByProcessIdAndNodeCode(Long processId, String nodeCode) {
        return selectLastOne(new LambdaQueryWrapperX<LaunchTaskRecordDO>()
                .eq(LaunchTaskRecordDO::getProcessId, processId)
                .eq(LaunchTaskRecordDO::getNodeCode, nodeCode)
                .orderByAsc(LaunchTaskRecordDO::getId));
    }

    default List<LaunchTaskRecordDO> selectListByProcessIds(Collection<Long> processIds) {
        if (processIds == null || processIds.isEmpty()) {
            return List.of();
        }
        return selectList(new LambdaQueryWrapperX<LaunchTaskRecordDO>()
                .in(LaunchTaskRecordDO::getProcessId, processIds)
                .orderByAsc(LaunchTaskRecordDO::getId));
    }

    default List<LaunchTaskRecordDO> selectListByProcessIdsAndCreateTimeBetween(Collection<Long> processIds,
                                                                              LocalDateTime start,
                                                                              LocalDateTime end) {
        if (processIds == null || processIds.isEmpty()) {
            return List.of();
        }
        return selectList(new LambdaQueryWrapperX<LaunchTaskRecordDO>()
                .in(LaunchTaskRecordDO::getProcessId, processIds)
                .ge(LaunchTaskRecordDO::getCreateTime, start)
                .lt(LaunchTaskRecordDO::getCreateTime, end)
                .orderByAsc(LaunchTaskRecordDO::getProcessId)
                .orderByAsc(LaunchTaskRecordDO::getCreateTime)
                .orderByAsc(LaunchTaskRecordDO::getId));
    }

    default List<LaunchTaskRecordDO> selectListByProcessIdOrderById(Long processId) {
        return selectList(new LambdaQueryWrapperX<LaunchTaskRecordDO>()
                .eq(LaunchTaskRecordDO::getProcessId, processId)
                .orderByAsc(LaunchTaskRecordDO::getId));
    }

}
