package cn.iocoder.flymo.module.flymoo.service.task.handler;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.convert.Convert;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.CompleteTaskReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.NodeOutputItemDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.task.LaunchNodeOutputDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.task.LaunchTaskRecordDO;
import cn.iocoder.flymo.module.flymoo.dal.mysql.task.LaunchNodeOutputMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.task.LaunchTaskRecordMapper;
import cn.iocoder.flymo.module.flymoo.enums.NodeCodeConstants;
import cn.iocoder.flymo.module.flymoo.enums.NodeDecisionConstants;
import jakarta.annotation.Resource;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.TaskService;
import org.flowable.task.api.Task;

import java.util.Comparator;
import java.util.List;

import static cn.iocoder.flymo.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.TASK_DECISION_INVALID;

/**
 * 会签 / 多实例审核节点处理器基类：复用默认输出落库与决定校验，
 * 提供「末人」判定所需的稳定查询（活跃任务计数、列表变量）与本轮聚合公共方法。
 */
public abstract class AbstractReviewNodeHandler implements NodeHandler {

    @Resource
    protected LaunchNodeOutputMapper nodeOutputMapper;

    @Resource
    protected LaunchTaskRecordMapper recordMapper;

    @Resource
    protected TaskService taskService;

    @Resource
    protected RuntimeService runtimeService;

    private static final List<String> DEFAULT_ALLOWED_DECISIONS = List.of(
            NodeDecisionConstants.APPROVE,
            NodeDecisionConstants.RETURN_SAMPLE_DELIVERY,
            NodeDecisionConstants.RETURN_CONFIRM_SAMPLE,
            NodeDecisionConstants.RETURN_STILL_IMAGE_COLOR_CORRECTION_ASSIGN,
            NodeDecisionConstants.RETURN_STILL_IMAGE_COLOR_CORRECTION,
            NodeDecisionConstants.RETURN_COPY_OUTPUT,
            NodeDecisionConstants.RETURN_STYLING_PLAN_REVIEW,
            NodeDecisionConstants.RETURN_IMAGE_GENERATION_ASSIGN,
            NodeDecisionConstants.RETURN_IMAGE_GENERATION,
            NodeDecisionConstants.RETURN_IMAGE_REVIEW_L1,
            NodeDecisionConstants.RETURN_RETOUCH_ASSIGN,
            NodeDecisionConstants.RETURN_RETOUCH,
            NodeDecisionConstants.RETURN_RETOUCH_REVIEW,
            NodeDecisionConstants.RETURN_STILL_IMAGE_RETOUCH_ASSIGN,
            NodeDecisionConstants.RETURN_STILL_IMAGE_RETOUCH,
            NodeDecisionConstants.RETURN_VIDEO_SCRIPT_PRODUCTION,
            NodeDecisionConstants.RETURN_VIDEO_PRODUCTION,
            NodeDecisionConstants.RETURN_PAGE_PRODUCTION_ASSIGN,
            NodeDecisionConstants.RETURN_STYLING_PLAN_OUTPUT,
            NodeDecisionConstants.RETURN_PAGE_REVIEW,
            NodeDecisionConstants.RETURN_MANUAL_PAGE_PRODUCTION_ASSIGN,
            NodeDecisionConstants.RETURN_MANUAL_PAGE_REVIEW);

    @Override
    public List<String> allowedDecisions(Task task) {
        return DEFAULT_ALLOWED_DECISIONS;
    }

    @Override
    public void validate(Long userId, Task task, CompleteTaskReqDTO req) {
        if (!allowedDecisions(task).contains(req.getDecision())) {
            throw exception(TASK_DECISION_INVALID);
        }
    }

    @Override
    public void persistOutputs(Long processId, Task task, CompleteTaskReqDTO req) {
        if (CollUtil.isEmpty(req.getOutputs())) {
            return;
        }
        for (NodeOutputItemDTO item : req.getOutputs()) {
            nodeOutputMapper.upsert(LaunchNodeOutputDO.builder()
                    .processId(processId)
                    .nodeCode(task.getFormKey())
                    .styleId(item.getStyleId() != null ? item.getStyleId() : 0L)
                    .outputCode(item.getOutputCode())
                    .dataType(item.getDataType() != null ? item.getDataType() : "")
                    .content(item.getContent())
                    .taskId(task.getId())
                    .build());
        }
    }

    /**
     * 同节点活跃任务数（含当前任务），仅用稳定 TaskService 查询，不依赖引擎内部计数
     */
    protected long activeTaskCount(Task task) {
        return taskService.createTaskQuery()
                .processInstanceId(task.getProcessInstanceId())
                .taskDefinitionKey(task.getTaskDefinitionKey())
                .count();
    }

    protected Long processId(Task task) {
        return Convert.toLong(runtimeService.getVariable(
                task.getProcessInstanceId(), NodeCodeConstants.VAR_PROCESS_ID));
    }

    @SuppressWarnings("unchecked")
    protected List<Long> reviewerIds(Task task, String variableName) {
        Object value = runtimeService.getVariable(task.getProcessInstanceId(), variableName);
        return value == null ? List.of() : (List<Long>) value;
    }

    protected NodeVariables localDecision(Task task, CompleteTaskReqDTO req) {
        return new NodeVariables().local(
                task.getTaskDefinitionKey() + NodeDecisionConstants.DECISION_SUFFIX, req.getDecision());
    }

    /**
     * 本轮会签聚合：取该 (process, node) 最近 reviewerCount 条记录，全部 APPROVE 才 true。
     *
     * <p>为什么用「最近 N 条」而非时间戳或引擎计数：记录表无周期列、也无本轮多实例启动时间；
     * 会签不提前终止，每轮恰好每位审核人落一条记录，故末人提交时（doComplete 已先 saveRecord
     * 插入当前记录）最近 N 条即本轮全部决定（含本次）；整改重做会再落 N 条新记录，
     * 旧周期的 APPROVE/RETURN 自然被挤出窗口，不污染本轮。N 取自列表变量，稳定可复现。</p>
     */
    protected boolean currentRoundAllApproved(Long processId, String nodeCode, int reviewerCount) {
        List<LaunchTaskRecordDO> records = recordMapper.selectListByProcessIdAndNodeCode(processId, nodeCode);
        records.sort(Comparator.comparing(LaunchTaskRecordDO::getId));
        int from = Math.max(0, records.size() - reviewerCount);
        for (int i = from; i < records.size(); i++) {
            if (!NodeDecisionConstants.APPROVE.equals(records.get(i).getDecision())) {
                return false;
            }
        }
        return true;
    }

}