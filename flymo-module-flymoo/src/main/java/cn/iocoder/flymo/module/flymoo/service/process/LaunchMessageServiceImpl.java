package cn.iocoder.flymo.module.flymoo.service.process;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.flymo.framework.common.exception.ErrorCode;
import cn.iocoder.flymo.module.bpm.service.task.BpmTaskService;
import cn.iocoder.flymo.module.flymoo.controller.admin.process.vo.TriggerManualBranchReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.process.vo.TriggerReshootReqDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.process.LaunchProcessDO;
import cn.iocoder.flymo.module.flymoo.enums.LaunchProcessStatusEnum;
import cn.iocoder.flymo.module.flymoo.enums.NodeCodeConstants;
import cn.iocoder.flymo.module.flymoo.service.aigeneration.AiGenerationService;
import jakarta.annotation.Resource;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.TaskService;
import org.flowable.eventsubscription.api.EventSubscription;
import org.flowable.task.api.Task;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import static cn.iocoder.flymo.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.LAUNCH_PROCESS_ASSIGNEE_KEY_INVALID;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.LAUNCH_TERMINATE_EVENT_NOT_EXISTS;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.MANUAL_BRANCH_ALREADY_STARTED;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.MANUAL_BRANCH_NODE_NOT_ALLOWED;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.RESHOOT_NODE_INVALID;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.TASK_NO_PERMISSION;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.TRIGGER_TASK_PROCESS_MISMATCH;

/**
 * 上新流程消息触发 Service 实现类（详设 §5.7）
 */
@Service
@Validated
public class LaunchMessageServiceImpl implements LaunchMessageService {

    private static final String MESSAGE_START_MANUAL_PAGE_BRANCH = "FLYMOO_START_MANUAL_PAGE_BRANCH";
    private static final String MESSAGE_REQUEST_STILL_PHOTO_RESHOOT = "FLYMOO_REQUEST_STILL_PHOTO_RESHOOT";
    private static final String MESSAGE_TERMINATE_PROCESS = "FLYMOO_TERMINATE_PROCESS";

    private static final String VAR_MANUAL_PAGE_BRANCH_STARTED = "manualPageBranchStarted";
    private static final String VAR_RESHOOT_ASSIGNEE = "reshootAssignee";

    private static final Set<String> ALLOWED_MANUAL_PAGE_ASSIGNEE_KEYS = Set.of(
            "manualPageProductionAssignAssignee", "manualPageProductionAssignee", "manualPageLaunchAssignAssignee");

    @Resource
    private RuntimeService runtimeService;

    @Resource
    private TaskService taskService;

    @Resource
    private RedissonClient redissonClient;

    @Resource
    private AiGenerationService aiGenerationService;

    @Resource
    private LaunchProcessService processService;

    @Resource
    private BpmTaskService bpmTaskService;

    @Override
    public void startManualPageBranch(Long userId, TriggerManualBranchReqDTO req) {
        String procInstId = processService.getProcessInstanceId(req.getId());
        RLock lock = redissonClient.getLock("flymoo:branch:trigger:" + req.getId());
        if (!lock.tryLock()) {
            throw exception(MANUAL_BRANCH_ALREADY_STARTED);
        }
        try {
            if (Boolean.TRUE.equals(runtimeService.getVariable(procInstId, VAR_MANUAL_PAGE_BRANCH_STARTED))) {
                throw exception(MANUAL_BRANCH_ALREADY_STARTED);
            }
            Task task = taskService.createTaskQuery().taskId(req.getTaskId()).singleResult();
            if (task == null) {
                throw exception(MANUAL_BRANCH_NODE_NOT_ALLOWED);
            }
            if (!Objects.equals(task.getProcessInstanceId(), procInstId)) {
                throw exception(TRIGGER_TASK_PROCESS_MISMATCH);
            }
            validateTaskOperator(userId, task);
            if (!processService.isManualBranchAllowedNode(task.getFormKey())) {
                throw exception(MANUAL_BRANCH_NODE_NOT_ALLOWED);
            }
            // 支线配置必须先落流程实例全局作用域：事件子流程启动后网关/多实例/会签读模型都从全局取，任务局部变量不可见
            runtimeService.setVariables(procInstId, buildBranchVariables(req));
            correlateMessage(MESSAGE_START_MANUAL_PAGE_BRANCH, procInstId, MANUAL_BRANCH_NODE_NOT_ALLOWED);
        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void requestStillPhotoReshoot(Long userId, TriggerReshootReqDTO req) {
        String procInstId = processService.getProcessInstanceId(req.getId());
        Task task = taskService.createTaskQuery().taskId(req.getTaskId()).singleResult();
        if (task == null || !isReshootableNode(task.getFormKey())) {
            throw exception(RESHOOT_NODE_INVALID);
        }
        if (!Objects.equals(task.getProcessInstanceId(), procInstId)) {
            throw exception(TRIGGER_TASK_PROCESS_MISMATCH);
        }
        validateTaskOperator(userId, task);
        Map<String, Object> variables = new HashMap<>();
        variables.put(VAR_RESHOOT_ASSIGNEE, req.getReshootAssignee());
        // 生产 BPMN 补拍节点取 ${stillPhotoReshootAssignee}，同步写一份避免 017 合流时变量名不一致
        variables.put("stillPhotoReshootAssignee", req.getReshootAssignee());
        runtimeService.setVariables(procInstId, variables);
        aiGenerationService.cancelRunningByNode(task.getProcessInstanceId(), task.getFormKey());
        // 先按芋道语义置任务 CANCEL：中断型边界随后派发 ACTIVITY_CANCELLED，监听器再置状态会因任务已删而抛
        // 「Task is already deleted」；已是终态时监听器直接跳过，既避免异常又保留 BPM 取消审计
        bpmTaskService.processTaskCanceled(task.getId());
        // 边界消息相关到被附着任务的执行；BPMN 连线监听器写 stillPhotoReshootReturnNode 决定补拍完成后重建哪个生成节点
        correlateMessage(MESSAGE_REQUEST_STILL_PHOTO_RESHOOT, procInstId, RESHOOT_NODE_INVALID);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void terminate(Long userId, Long processId, String reason) {
        LaunchProcessDO process = processService.getProcess(processId);
        if (Objects.equals(process.getStatus(), LaunchProcessStatusEnum.TERMINATED.getStatus())) {
            return;
        }
        correlateMessage(MESSAGE_TERMINATE_PROCESS, process.getProcessInstanceId(),
                LAUNCH_TERMINATE_EVENT_NOT_EXISTS);
        processService.markTerminated(processId, userId, reason);
    }

    private Map<String, Object> buildBranchVariables(TriggerManualBranchReqDTO req) {
        Map<String, Object> variables = new HashMap<>();
        putValidatedManualAssignees(variables, req.getManualPageAssignees());
        variables.put("manualPageReviewerIds", req.getManualPageReviewerIds());
        // LaunchTargetDTO 未实现 Serializable，转 List<Map> 与 002/013 launchTargets 一致，保留多实例集合语义
        List<Map<String, Object>> targets = req.getManualLaunchTargets().stream().map(target -> {
            Map<String, Object> item = new HashMap<>();
            item.put("platformCode", target.getPlatformCode());
            item.put("assignee", target.getAssignee());
            item.put("deadline", target.getDeadline());
            return item;
        }).collect(Collectors.toList());
        variables.put("manualLaunchTargets", targets);
        variables.put("manualProductLaunchAssigneeIds", req.getManualLaunchTargets().stream()
                .map(target -> target.getAssignee()).toList());
        return variables;
    }

    private void putValidatedManualAssignees(Map<String, Object> variables, Map<String, String> assignees) {
        if (assignees == null) {
            return;
        }
        assignees.forEach((key, value) -> {
            if (StrUtil.isBlank(key) || !ALLOWED_MANUAL_PAGE_ASSIGNEE_KEYS.contains(key)) {
                throw exception(LAUNCH_PROCESS_ASSIGNEE_KEY_INVALID, StrUtil.blankToDefault(key, "<空>"));
            }
            variables.put(key, value);
        });
    }

    /**
     * 对象级任务鉴权：已指派任务只允许指派人触发；未指派任务沿用候选池语义。
     */
    private void validateTaskOperator(Long userId, Task task) {
        String assignee = task.getAssignee();
        if (StrUtil.isNotBlank(assignee) && (userId == null || !String.valueOf(userId).equals(assignee))) {
            throw exception(TASK_NO_PERMISSION);
        }
    }

    private boolean isReshootableNode(String nodeCode) {
        return NodeCodeConstants.IMAGE_GENERATION.equals(nodeCode)
                || NodeCodeConstants.IMAGE_GENERATION_AFTER_L1.equals(nodeCode);
    }

    /**
     * Flowable 8 把消息订阅挂在专用子执行上（事件子流程 scope 执行 / 边界事件执行），既不是流程实例也不是任务执行，
     * 因此必须按订阅反查 executionId 再相关，直接传 procInstId / task.executionId 会报「无该消息订阅」
     */
    private void correlateMessage(String messageName, String procInstId, ErrorCode noSubscriptionError) {
        EventSubscription subscription = runtimeService.createEventSubscriptionQuery()
                .processInstanceId(procInstId).eventName(messageName).list().stream()
                .findFirst().orElse(null);
        if (subscription == null) {
            throw exception(noSubscriptionError);
        }
        runtimeService.messageEventReceived(messageName, subscription.getExecutionId());
    }

}