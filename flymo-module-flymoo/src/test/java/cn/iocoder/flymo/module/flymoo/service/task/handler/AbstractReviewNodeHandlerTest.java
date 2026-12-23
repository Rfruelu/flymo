package cn.iocoder.flymo.module.flymoo.service.task.handler;

import cn.iocoder.flymo.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.task.LaunchTaskRecordDO;
import cn.iocoder.flymo.module.flymoo.dal.mysql.task.LaunchTaskRecordMapper;
import cn.iocoder.flymo.module.flymoo.enums.NodeCodeConstants;
import cn.iocoder.flymo.module.flymoo.enums.NodeDecisionConstants;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

/**
 * {@link AbstractReviewNodeHandler#currentRoundAllApproved} 聚合窗口单元测试：
 * 末 N 条窗口、任一 RETURN → false、整改重做周期隔离、按 id 排序。
 */
public class AbstractReviewNodeHandlerTest extends BaseMockitoUnitTest {

    private static final Long PROCESS_ID = 100L;
    private static final String NODE = NodeCodeConstants.STYLING_PLAN_REVIEW;

    @Mock
    private LaunchTaskRecordMapper recordMapper;

    @InjectMocks
    private StylingPlanReviewHandler handler;

    private LaunchTaskRecordDO record(long id, String decision) {
        return LaunchTaskRecordDO.builder().id(id).decision(decision).build();
    }

    private void stubRecords(LaunchTaskRecordDO... records) {
        when(recordMapper.selectListByProcessIdAndNodeCode(PROCESS_ID, NODE))
                .thenReturn(new ArrayList<>(List.of(records)));
    }

    @Test
    public void testCurrentRound_allApprove_true() {
        stubRecords(record(1, NodeDecisionConstants.APPROVE), record(2, NodeDecisionConstants.APPROVE));
        assertTrue(handler.currentRoundAllApproved(PROCESS_ID, NODE, 2));
    }

    @Test
    public void testCurrentRound_anyReturn_false() {
        stubRecords(record(1, NodeDecisionConstants.APPROVE),
                record(2, NodeDecisionConstants.RETURN_STYLING_PLAN_OUTPUT));
        assertFalse(handler.currentRoundAllApproved(PROCESS_ID, NODE, 2));
    }

    @Test
    public void testCurrentRound_nonLastReturn_false() {
        stubRecords(record(1, NodeDecisionConstants.RETURN_STYLING_PLAN_OUTPUT),
                record(2, NodeDecisionConstants.APPROVE));
        assertFalse(handler.currentRoundAllApproved(PROCESS_ID, NODE, 2));
    }

    @Test
    public void testCycleIsolation_oldReturnExcluded_true() {
        // 旧周期 [通过, 驳回] + 新周期 [通过, 通过]，窗口仅取最近 2 条
        stubRecords(record(1, NodeDecisionConstants.APPROVE),
                record(2, NodeDecisionConstants.RETURN_STYLING_PLAN_OUTPUT),
                record(3, NodeDecisionConstants.APPROVE),
                record(4, NodeDecisionConstants.APPROVE));
        assertTrue(handler.currentRoundAllApproved(PROCESS_ID, NODE, 2));
    }

    @Test
    public void testCycleIsolation_oldApproveExcluded_newReturnFalse() {
        // 旧周期全通过 + 新周期含驳回 → false（旧 APPROVE 不掩盖本轮驳回）
        stubRecords(record(1, NodeDecisionConstants.APPROVE),
                record(2, NodeDecisionConstants.APPROVE),
                record(3, NodeDecisionConstants.RETURN_STYLING_PLAN_OUTPUT),
                record(4, NodeDecisionConstants.APPROVE));
        assertFalse(handler.currentRoundAllApproved(PROCESS_ID, NODE, 2));
    }

    @Test
    public void testCycleIsolation_multipleRounds_onlyLastRound() {
        stubRecords(record(1, NodeDecisionConstants.APPROVE),
                record(2, NodeDecisionConstants.RETURN_STYLING_PLAN_OUTPUT),
                record(3, NodeDecisionConstants.RETURN_STYLING_PLAN_OUTPUT),
                record(4, NodeDecisionConstants.APPROVE),
                record(5, NodeDecisionConstants.APPROVE),
                record(6, NodeDecisionConstants.APPROVE));
        assertTrue(handler.currentRoundAllApproved(PROCESS_ID, NODE, 2));
    }

    @Test
    public void testCurrentRound_sortsById() {
        // 入参乱序，按 id 升序后窗口为最近 2 条 [驳回(2), 通过(3)] → false
        stubRecords(record(3, NodeDecisionConstants.APPROVE),
                record(1, NodeDecisionConstants.APPROVE),
                record(2, NodeDecisionConstants.RETURN_STYLING_PLAN_OUTPUT));
        assertFalse(handler.currentRoundAllApproved(PROCESS_ID, NODE, 2));
    }

    @Test
    public void testCurrentRound_fewerRecordsThanReviewers() {
        stubRecords(record(1, NodeDecisionConstants.APPROVE));
        assertTrue(handler.currentRoundAllApproved(PROCESS_ID, NODE, 2));
    }

}