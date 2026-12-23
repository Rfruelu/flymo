package cn.iocoder.flymo.module.flymoo.service.task;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.flymo.module.flymoo.controller.admin.process.vo.LaunchTargetDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.PlatformDecisionDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.task.LaunchPlatformReviewDO;
import cn.iocoder.flymo.module.flymoo.dal.mysql.task.LaunchPlatformReviewMapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 上新平台审核结果 Service 实现类
 */
@Service
public class LaunchPlatformReviewServiceImpl implements LaunchPlatformReviewService {

    @Resource
    private LaunchPlatformReviewMapper platformReviewMapper;

    @Override
    public void prebuild(Long processId, String branchType, List<LaunchTargetDTO> targets) {
        if (CollUtil.isEmpty(targets)) {
            return;
        }
        for (LaunchTargetDTO target : targets) {
            platformReviewMapper.insert(LaunchPlatformReviewDO.builder()
                    .processId(processId)
                    .branchType(branchType)
                    .platformCode(target.getPlatformCode())
                    .assigneeId(target.getAssignee() != null ? target.getAssignee() : 0L)
                    .deadline(target.getDeadline())
                    .decision("")
                    .comment("")
                    .build());
        }
    }

    @Override
    public void upsert(Long processId, String branchType, PlatformDecisionDTO decision, String comment) {
        if (decision == null || StrUtil.isBlank(decision.getPlatformCode())) {
            return;
        }
        platformReviewMapper.upsert(LaunchPlatformReviewDO.builder()
                .processId(processId)
                .branchType(branchType)
                .platformCode(decision.getPlatformCode())
                .decision(decision.getDecision())
                .comment(StrUtil.nullToEmpty(comment))
                .reviewTime(LocalDateTime.now())
                .build());
    }

    @Override
    public boolean allApproved(Long processId, String branchType) {
        return platformReviewMapper.allApproved(processId, branchType);
    }

}