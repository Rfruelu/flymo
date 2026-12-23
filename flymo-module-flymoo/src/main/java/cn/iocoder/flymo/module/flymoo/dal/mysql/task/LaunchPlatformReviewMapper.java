package cn.iocoder.flymo.module.flymoo.dal.mysql.task;

import cn.iocoder.flymo.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.flymo.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.task.LaunchPlatformReviewDO;
import cn.iocoder.flymo.module.flymoo.enums.NodeDecisionConstants;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface LaunchPlatformReviewMapper extends BaseMapperX<LaunchPlatformReviewDO> {

    default LaunchPlatformReviewDO selectByUnique(Long processId, String branchType, String platformCode) {
        return selectOne(new LambdaQueryWrapperX<LaunchPlatformReviewDO>()
                .eq(LaunchPlatformReviewDO::getProcessId, processId)
                .eq(LaunchPlatformReviewDO::getBranchType, branchType)
                .eq(LaunchPlatformReviewDO::getPlatformCode, platformCode));
    }

    default List<LaunchPlatformReviewDO> selectByProcessAndBranch(Long processId, String branchType) {
        return selectList(new LambdaQueryWrapperX<LaunchPlatformReviewDO>()
                .eq(LaunchPlatformReviewDO::getProcessId, processId)
                .eq(LaunchPlatformReviewDO::getBranchType, branchType));
    }

    /**
     * 按唯一键（流程+分支+平台）upsert：同键覆盖，null 字段不覆盖已有值
     */
    default void upsert(LaunchPlatformReviewDO review) {
        LaunchPlatformReviewDO existing = selectByUnique(review.getProcessId(),
                review.getBranchType(), review.getPlatformCode());
        if (existing == null) {
            insert(review);
        } else {
            review.setId(existing.getId());
            updateById(review);
        }
    }

    /**
     * 全部平台 APPROVE 才 true；无行视为未聚合（false）
     */
    default boolean allApproved(Long processId, String branchType) {
        List<LaunchPlatformReviewDO> reviews = selectByProcessAndBranch(processId, branchType);
        return !reviews.isEmpty() && reviews.stream()
                .allMatch(review -> NodeDecisionConstants.APPROVE.equals(review.getDecision()));
    }

}