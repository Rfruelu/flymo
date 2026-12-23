package cn.iocoder.flymo.module.flymoo.dal.mysql.aigeneration;

import cn.iocoder.flymo.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.flymo.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationCallDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface AiGenerationCallMapper extends BaseMapperX<AiGenerationCallDO> {

    default AiGenerationCallDO selectByIdempotencyKey(String idempotencyKey) {
        return selectOne(AiGenerationCallDO::getIdempotencyKey, idempotencyKey);
    }

    default List<AiGenerationCallDO> selectListByCreateTimeBetween(LocalDateTime start, LocalDateTime end) {
        return selectList(new LambdaQueryWrapperX<AiGenerationCallDO>()
                .ge(AiGenerationCallDO::getCreateTime, start)
                .lt(AiGenerationCallDO::getCreateTime, end)
                .orderByAsc(AiGenerationCallDO::getId));
    }

    default List<AiGenerationCallDO> selectListByTaskId(Long taskId) {
        return selectList(new LambdaQueryWrapperX<AiGenerationCallDO>()
                .eq(AiGenerationCallDO::getTaskId, taskId)
                .orderByAsc(AiGenerationCallDO::getId));
    }

    default List<AiGenerationCallDO> selectListByPlanId(Long planId) {
        return selectList(new LambdaQueryWrapperX<AiGenerationCallDO>()
                .eq(AiGenerationCallDO::getPlanId, planId)
                .orderByAsc(AiGenerationCallDO::getId));
    }

    default List<AiGenerationCallDO> selectListByTaskAndTypeAndStatus(Long taskId, String callType, String status) {
        return selectList(new LambdaQueryWrapperX<AiGenerationCallDO>()
                .eq(AiGenerationCallDO::getTaskId, taskId)
                .eq(AiGenerationCallDO::getCallType, callType)
                .eq(AiGenerationCallDO::getStatus, status)
                .orderByAsc(AiGenerationCallDO::getId));
    }

    default boolean updateStatus(Long id, String fromStatus, String toStatus, String externalTaskId,
                                 String responseSnapshot, String outputSnapshot, List<String> resultUrls,
                                 String errorMsg) {
        AiGenerationCallDO update = new AiGenerationCallDO();
        update.setStatus(toStatus);
        update.setExternalTaskId(externalTaskId);
        update.setResponseSnapshot(responseSnapshot);
        update.setOutputSnapshot(outputSnapshot);
        update.setResultUrls(resultUrls);
        update.setErrorMsg(errorMsg);
        update.setUpdateTime(LocalDateTime.now());
        return update(update, new LambdaUpdateWrapper<AiGenerationCallDO>()
                .eq(AiGenerationCallDO::getId, id)
                .eq(AiGenerationCallDO::getStatus, fromStatus)) > 0;
    }

    /**
     * 超时/异常收敛为结果未知后，把仍停在 STARTED 的调用账本一并标为 OUTCOME_UNKNOWN。
     */
    default int markStartedOutcomeUnknownForUnknownTasks(String errorMsg) {
        return update(new LambdaUpdateWrapper<AiGenerationCallDO>()
                .eq(AiGenerationCallDO::getStatus, AiGenerationCallDO.STATUS_STARTED)
                .inSql(AiGenerationCallDO::getTaskId,
                        "SELECT id FROM flymoo_ai_generation_task WHERE status = 60 AND deleted = 0")
                .set(AiGenerationCallDO::getStatus, AiGenerationCallDO.STATUS_OUTCOME_UNKNOWN)
                .set(AiGenerationCallDO::getErrorMsg, errorMsg)
                .set(AiGenerationCallDO::getUpdateTime, LocalDateTime.now()));
    }

}
