package cn.iocoder.flymo.module.flymoo.dal.mysql.aigeneration;

import cn.iocoder.flymo.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationPlanDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDateTime;

@Mapper
public interface AiGenerationPlanMapper extends BaseMapperX<AiGenerationPlanDO> {

    default AiGenerationPlanDO selectByRequestId(String requestId) {
        return selectOne(AiGenerationPlanDO::getRequestId, requestId);
    }

    default boolean approve(Long id, Long approvedBy, LocalDateTime approvedAt) {
        return update(new LambdaUpdateWrapper<AiGenerationPlanDO>()
                .eq(AiGenerationPlanDO::getId, id)
                .eq(AiGenerationPlanDO::getStatus, AiGenerationPlanDO.STATUS_PENDING_APPROVAL)
                .set(AiGenerationPlanDO::getStatus, AiGenerationPlanDO.STATUS_APPROVED)
                .set(AiGenerationPlanDO::getApprovedBy, approvedBy)
                .set(AiGenerationPlanDO::getApprovedAt, approvedAt)
                .set(AiGenerationPlanDO::getUpdateTime, LocalDateTime.now())) > 0;
    }

    default boolean approveToPendingSecondary(Long id, Long approvedBy, LocalDateTime approvedAt) {
        return update(new LambdaUpdateWrapper<AiGenerationPlanDO>()
                .eq(AiGenerationPlanDO::getId, id)
                .eq(AiGenerationPlanDO::getStatus, AiGenerationPlanDO.STATUS_PENDING_APPROVAL)
                .set(AiGenerationPlanDO::getStatus, AiGenerationPlanDO.STATUS_PENDING_SECONDARY_APPROVAL)
                .set(AiGenerationPlanDO::getApprovedBy, approvedBy)
                .set(AiGenerationPlanDO::getApprovedAt, approvedAt)
                .set(AiGenerationPlanDO::getUpdateTime, LocalDateTime.now())) > 0;
    }

    default boolean secondaryApprove(Long id, Long secondaryApprovedBy, LocalDateTime secondaryApprovedAt) {
        return update(new LambdaUpdateWrapper<AiGenerationPlanDO>()
                .eq(AiGenerationPlanDO::getId, id)
                .eq(AiGenerationPlanDO::getStatus, AiGenerationPlanDO.STATUS_PENDING_SECONDARY_APPROVAL)
                .set(AiGenerationPlanDO::getStatus, AiGenerationPlanDO.STATUS_APPROVED)
                .set(AiGenerationPlanDO::getSecondaryApprovedBy, secondaryApprovedBy)
                .set(AiGenerationPlanDO::getSecondaryApprovedAt, secondaryApprovedAt)
                .set(AiGenerationPlanDO::getUpdateTime, LocalDateTime.now())) > 0;
    }

    default boolean cancel(Long id) {
        return update(new LambdaUpdateWrapper<AiGenerationPlanDO>()
                .eq(AiGenerationPlanDO::getId, id)
                .in(AiGenerationPlanDO::getStatus, AiGenerationPlanDO.STATUS_PENDING_APPROVAL,
                        AiGenerationPlanDO.STATUS_PENDING_SECONDARY_APPROVAL)
                .set(AiGenerationPlanDO::getStatus, AiGenerationPlanDO.STATUS_CANCELED)
                .set(AiGenerationPlanDO::getUpdateTime, LocalDateTime.now())) > 0;
    }

}
