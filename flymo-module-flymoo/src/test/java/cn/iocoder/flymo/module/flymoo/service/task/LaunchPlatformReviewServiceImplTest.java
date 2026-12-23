package cn.iocoder.flymo.module.flymoo.service.task;

import cn.iocoder.flymo.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.flymo.module.flymoo.controller.admin.process.vo.LaunchTargetDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.PlatformDecisionDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.task.LaunchPlatformReviewDO;
import cn.iocoder.flymo.module.flymoo.dal.mysql.task.LaunchPlatformReviewMapper;
import cn.iocoder.flymo.module.flymoo.enums.BranchTypeEnum;
import cn.iocoder.flymo.module.flymoo.enums.NodeDecisionConstants;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link LaunchPlatformReviewServiceImpl} 的单元测试（H2）：
 * 预建行、幂等 upsert、全通过聚合、主线/支线隔离
 */
@Import(LaunchPlatformReviewServiceImpl.class)
public class LaunchPlatformReviewServiceImplTest extends BaseDbUnitTest {

    @Resource
    private LaunchPlatformReviewServiceImpl platformReviewService;

    @Resource
    private LaunchPlatformReviewMapper platformReviewMapper;

    private LaunchTargetDTO buildTarget(String platformCode, Long assignee, LocalDateTime deadline) {
        LaunchTargetDTO target = new LaunchTargetDTO();
        target.setPlatformCode(platformCode);
        target.setAssignee(assignee);
        target.setDeadline(deadline);
        return target;
    }

    private PlatformDecisionDTO buildDecision(String platformCode, String decision) {
        PlatformDecisionDTO dto = new PlatformDecisionDTO();
        dto.setPlatformCode(platformCode);
        dto.setDecision(decision);
        return dto;
    }

    @Test
    public void testPrebuild_oneRowPerTarget() {
        LocalDateTime deadline = LocalDateTime.of(2026, 12, 1, 0, 0);
        platformReviewService.prebuild(100L, BranchTypeEnum.MAIN.getType(), List.of(
                buildTarget("TAOBAO", 6L, deadline), buildTarget("JD", 7L, deadline.plusDays(1))));

        List<LaunchPlatformReviewDO> rows = platformReviewMapper.selectByProcessAndBranch(
                100L, BranchTypeEnum.MAIN.getType());
        assertEquals(2, rows.size());
        LaunchPlatformReviewDO taobao = rows.stream()
                .filter(row -> "TAOBAO".equals(row.getPlatformCode())).findFirst().orElseThrow();
        assertEquals(6L, taobao.getAssigneeId());
        assertEquals(deadline, taobao.getDeadline());
        assertEquals("", taobao.getDecision());
        assertNull(taobao.getReviewTime());
    }

    @Test
    public void testUpsert_idempotentByUniqueKey() {
        LocalDateTime deadline = LocalDateTime.of(2026, 12, 1, 0, 0);
        platformReviewService.prebuild(100L, BranchTypeEnum.MAIN.getType(),
                List.of(buildTarget("TAOBAO", 6L, deadline)));

        platformReviewService.upsert(100L, BranchTypeEnum.MAIN.getType(),
                buildDecision("TAOBAO", NodeDecisionConstants.APPROVE), "同意");
        platformReviewService.upsert(100L, BranchTypeEnum.MAIN.getType(),
                buildDecision("TAOBAO", NodeDecisionConstants.RETURN), "驳回");

        List<LaunchPlatformReviewDO> rows = platformReviewMapper.selectByProcessAndBranch(
                100L, BranchTypeEnum.MAIN.getType());
        assertEquals(1, rows.size());
        LaunchPlatformReviewDO row = rows.get(0);
        assertEquals(NodeDecisionConstants.RETURN, row.getDecision());
        assertEquals("驳回", row.getComment());
        assertNotNull(row.getReviewTime());
        // 预建字段不被决定 upsert 覆盖
        assertEquals(6L, row.getAssigneeId());
        assertEquals(deadline, row.getDeadline());
    }

    @Test
    public void testUpsert_nullDecisionNoop() {
        platformReviewService.upsert(100L, BranchTypeEnum.MAIN.getType(), null, "意见");
        assertTrue(platformReviewMapper.selectByProcessAndBranch(100L, BranchTypeEnum.MAIN.getType()).isEmpty());
    }

    @Test
    public void testAllApproved_aggregatesOnlyWhenEveryRowApprove() {
        LocalDateTime deadline = LocalDateTime.of(2026, 12, 1, 0, 0);
        assertFalse(platformReviewService.allApproved(100L, BranchTypeEnum.MAIN.getType()));

        platformReviewService.prebuild(100L, BranchTypeEnum.MAIN.getType(), List.of(
                buildTarget("TAOBAO", 6L, deadline), buildTarget("JD", 7L, deadline)));
        assertFalse(platformReviewService.allApproved(100L, BranchTypeEnum.MAIN.getType()));

        platformReviewService.upsert(100L, BranchTypeEnum.MAIN.getType(),
                buildDecision("TAOBAO", NodeDecisionConstants.APPROVE), null);
        assertFalse(platformReviewService.allApproved(100L, BranchTypeEnum.MAIN.getType()));

        platformReviewService.upsert(100L, BranchTypeEnum.MAIN.getType(),
                buildDecision("JD", NodeDecisionConstants.APPROVE), null);
        assertTrue(platformReviewService.allApproved(100L, BranchTypeEnum.MAIN.getType()));

        platformReviewService.upsert(100L, BranchTypeEnum.MAIN.getType(),
                buildDecision("JD", NodeDecisionConstants.RETURN), "驳回");
        assertFalse(platformReviewService.allApproved(100L, BranchTypeEnum.MAIN.getType()));
    }

    @Test
    public void testBranchIsolation_samePlatformDifferentBranch() {
        LocalDateTime deadline = LocalDateTime.of(2026, 12, 1, 0, 0);
        platformReviewService.prebuild(100L, BranchTypeEnum.MAIN.getType(),
                List.of(buildTarget("TAOBAO", 6L, deadline)));
        platformReviewService.prebuild(100L, BranchTypeEnum.MANUAL_PAGE_BRANCH.getType(),
                List.of(buildTarget("TAOBAO", 8L, deadline)));

        platformReviewService.upsert(100L, BranchTypeEnum.MAIN.getType(),
                buildDecision("TAOBAO", NodeDecisionConstants.APPROVE), null);

        assertTrue(platformReviewService.allApproved(100L, BranchTypeEnum.MAIN.getType()));
        assertFalse(platformReviewService.allApproved(100L, BranchTypeEnum.MANUAL_PAGE_BRANCH.getType()));
        LaunchPlatformReviewDO manual = platformReviewMapper.selectByUnique(
                100L, BranchTypeEnum.MANUAL_PAGE_BRANCH.getType(), "TAOBAO");
        assertEquals("", manual.getDecision());
        assertEquals(8L, manual.getAssigneeId());
    }

}