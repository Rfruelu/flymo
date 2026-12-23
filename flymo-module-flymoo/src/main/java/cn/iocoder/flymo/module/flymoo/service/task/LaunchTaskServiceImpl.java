package cn.iocoder.flymo.module.flymoo.service.task;

import cn.hutool.core.convert.Convert;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.flymo.framework.common.enums.CommonStatusEnum;
import cn.iocoder.flymo.framework.common.pojo.PageResult;
import cn.iocoder.flymo.framework.common.util.object.BeanUtils;
import cn.iocoder.flymo.module.bpm.dal.dataobject.definition.BpmFormDO;
import cn.iocoder.flymo.module.bpm.service.definition.BpmFormService;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.CompleteTaskReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.CountersignInfoDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.LaunchTaskDetailRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.LaunchTaskPageReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.LaunchTaskRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.NodeOutputItemDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.PlatformReviewItemDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.process.LaunchProcessDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.task.LaunchNodePlanDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.task.LaunchTaskRecordDO;
import cn.iocoder.flymo.module.flymoo.dal.mysql.process.LaunchProcessMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.task.LaunchNodeOutputMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.task.LaunchNodePlanMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.task.LaunchPlatformReviewMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.task.LaunchTaskRecordMapper;
import cn.iocoder.flymo.module.flymoo.enums.BranchTypeEnum;
import cn.iocoder.flymo.module.flymoo.enums.NodeCodeConstants;
import cn.iocoder.flymo.module.flymoo.service.style.LaunchStyleService;
import cn.iocoder.flymo.module.flymoo.service.task.handler.NodeHandler;
import cn.iocoder.flymo.module.flymoo.service.task.handler.NodeHandlerFactory;
import jakarta.annotation.Resource;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.TaskService;
import org.flowable.task.api.Task;
import org.flowable.task.api.TaskQuery;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

import static cn.iocoder.flymo.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.*;

/**
 * 上新任务 Service 实现类
 */
@Service
@Validated
public class LaunchTaskServiceImpl implements LaunchTaskService {

    @Resource
    private TaskService taskService;

    @Resource
    private RuntimeService runtimeService;

    @Resource
    private RedissonClient redissonClient;

    @Resource
    private NodeHandlerFactory nodeHandlerFactory;

    @Resource
    private LaunchRequirementService requirementService;

    @Resource
    private LaunchTaskTxService txService;

    @Resource
    private LaunchProcessMapper processMapper;

    @Resource
    private LaunchStyleService styleService;

    @Resource
    private LaunchTaskRecordMapper recordMapper;

    @Resource
    private LaunchNodeOutputMapper nodeOutputMapper;

    @Resource
    private LaunchNodePlanMapper nodePlanMapper;

    @Resource
    private LaunchPlatformReviewMapper platformReviewMapper;

    @Resource
    private BpmFormService formService;

    @Override
    public PageResult<LaunchTaskRespDTO> getTaskPage(Long userId, LaunchTaskPageReqDTO req) {
        // 1. 按 nodeCode（formKey）查询 Flowable 待办任务
        TaskQuery query = taskService.createTaskQuery()
                .processDefinitionKey(NodeCodeConstants.PROCESS_DEFINITION_KEY)
                .taskFormKey(req.getNodeCode())
                .includeProcessVariables()
                .orderByTaskCreateTime().desc();
        if (!Boolean.FALSE.equals(req.getOnlyMine())) {
            query.taskAssignee(String.valueOf(userId));
        }
        List<Task> tasks = query.list();
        if (tasks.isEmpty()) {
            return PageResult.empty();
        }

        // 2. 关联业务主表，按业务条件过滤
        List<Long> processIds = tasks.stream()
                .map(task -> Convert.toLong(task.getProcessVariables().get(NodeCodeConstants.VAR_PROCESS_ID)))
                .filter(Objects::nonNull).distinct().collect(Collectors.toList());
        Map<Long, LaunchProcessDO> processMap = processIds.isEmpty() ? Map.of()
                : processMapper.selectByIds(processIds).stream()
                        .collect(Collectors.toMap(LaunchProcessDO::getId, Function.identity()));
        // 批量加载节点计划（key = processId:nodeCode），避免逐任务 N+1 查询
        Map<String, LaunchNodePlanDO> planMap = processIds.isEmpty() ? Map.of()
                : nodePlanMapper.selectListByProcessIds(processIds).stream()
                        .collect(Collectors.toMap(plan -> plan.getProcessId() + ":" + plan.getNodeCode(),
                                Function.identity(), (first, second) -> first));
        List<LaunchTaskRespDTO> list = tasks.stream()
                .filter(task -> {
                    LaunchProcessDO process = processMap.get(
                            Convert.toLong(task.getProcessVariables().get(NodeCodeConstants.VAR_PROCESS_ID)));
                    return process != null
                            && (StrUtil.isBlank(req.getDevelopYear()) || req.getDevelopYear().equals(process.getDevelopYear()))
                            && (StrUtil.isBlank(req.getMainPlatform()) || req.getMainPlatform().equals(process.getMainPlatform()))
                            && (StrUtil.isBlank(req.getCreator()) || req.getCreator().equals(process.getCreator()));
                })
                .map(task -> buildTaskResp(task, processMap, planMap))
                .filter(Objects::nonNull)
                .collect(Collectors.toList());

        // 3. 内存分页（单节点待办量小；业务过滤在引擎查询之后，无法直接下推）
        return paginate(list, req.getPageNo(), req.getPageSize());
    }

    private LaunchTaskRespDTO buildTaskResp(Task task, Map<Long, LaunchProcessDO> processMap,
                                            Map<String, LaunchNodePlanDO> planMap) {
        Long processId = Convert.toLong(task.getProcessVariables().get(NodeCodeConstants.VAR_PROCESS_ID));
        LaunchProcessDO process = processId != null ? processMap.get(processId) : null;
        if (process == null) {
            return null;
        }
        LaunchTaskRespDTO resp = new LaunchTaskRespDTO();
        resp.setTaskId(task.getId());
        resp.setProcessId(processId);
        resp.setBusinessKey(process.getBusinessKey());
        resp.setNodeCode(task.getFormKey());
        resp.setNodeName(task.getName());
        resp.setDevelopYear(process.getDevelopYear());
        resp.setSeason(process.getSeason());
        resp.setMainPlatform(process.getMainPlatform());
        resp.setKeyStyle(process.getKeyStyle());
        resp.setAssigneeId(Convert.toLong(task.getAssignee()));
        // 逾期 = 计划结束时间早于当前且任务未完成；待办查询天然未完成，查询时计算不落冗余字段
        LaunchNodePlanDO plan = planMap.get(processId + ":" + task.getFormKey());
        resp.setPlanEndTime(plan != null ? plan.getPlanEndTime() : null);
        resp.setOverdue(plan != null && plan.getPlanEndTime() != null
                && plan.getPlanEndTime().isBefore(LocalDateTime.now()));
        // 冻结不落库：列表已带流程变量，实时读 videoReviewApproved 计算（详设 §5.5）
        resp.setFrozen(isLaunchNode(task.getFormKey())
                && !Boolean.TRUE.equals(task.getProcessVariables().get("videoReviewApproved")));
        resp.setCreateTime(task.getCreateTime() != null
                ? LocalDateTime.ofInstant(task.getCreateTime().toInstant(), ZoneId.systemDefault()) : null);
        return resp;
    }

    private PageResult<LaunchTaskRespDTO> paginate(List<LaunchTaskRespDTO> list, Integer pageNo, Integer pageSize) {
        int total = list.size();
        if (Objects.equals(pageSize, -1)) {
            return new PageResult<>(list, (long) total);
        }
        int from = Math.max(0, (pageNo - 1) * pageSize);
        int to = Math.min(total, from + pageSize);
        return new PageResult<>(from < to ? list.subList(from, to) : List.of(), (long) total);
    }

    @Override
    public LaunchTaskDetailRespDTO getTaskDetail(Long userId, String taskId) {
        Task task = taskService.createTaskQuery().taskId(taskId)
                .processDefinitionKey(NodeCodeConstants.PROCESS_DEFINITION_KEY).singleResult();
        if (task == null) {
            throw exception(TASK_NOT_EXISTS);
        }
        validateTaskOperator(userId, task);
        Long processId = Convert.toLong(runtimeService.getVariable(
                task.getProcessInstanceId(), NodeCodeConstants.VAR_PROCESS_ID));
        NodeHandler handler = nodeHandlerFactory.get(task.getFormKey());

        LaunchTaskDetailRespDTO detail = new LaunchTaskDetailRespDTO();
        detail.setTaskId(taskId);
        detail.setProcessId(processId);
        detail.setNodeCode(task.getFormKey());
        // nodeCode → formId 绑定：bpm_form.name = nodeCode（详设 §6.2），仅取启用表单
        detail.setFormId(resolveFormId(task.getFormKey()));
        LaunchTaskRecordDO record = recordMapper.selectLatestByProcessIdAndNodeCode(processId, task.getFormKey());
        detail.setFormData(record != null && record.getFormData() != null ? record.getFormData() : new HashMap<>());
        detail.setOutputs(BeanUtils.toBean(
                nodeOutputMapper.selectListByProcessAndNode(processId, task.getFormKey()), NodeOutputItemDTO.class));
        detail.setStyles(styleService.listByProcessId(processId));
        // 冻结不落库（详设 §5.5 / 概设 §6.3）：实时读全局 videoReviewApproved 计算，
        // 视频审核通过后原上新任务即时解锁，无需重建；approvalEnabled = !frozen 由前端据此禁用「通过」
        boolean launchNode = isLaunchNode(task.getFormKey());
        boolean frozen = launchNode && !Boolean.TRUE.equals(runtimeService.getVariable(
                task.getProcessInstanceId(), "videoReviewApproved"));
        detail.setFrozen(frozen);
        detail.setWaitingAction(frozen ? "RETURN_TO_ACTIVE_VIDEO_TASK" : null);
        if (frozen) {
            Task videoTask = findWaitingVideoTask(task.getProcessInstanceId());
            if (videoTask != null) {
                detail.setWaitingActionTaskId(videoTask.getId());
                detail.setWaitingActionNodeCode(videoTask.getFormKey());
            }
        }
        detail.setAllowedDecisions(handler.allowedDecisions(task));
        String branchType = NodeCodeConstants.MANUAL_PRODUCT_LAUNCH.equals(task.getFormKey())
                ? BranchTypeEnum.MANUAL_PAGE_BRANCH.getType() : BranchTypeEnum.MAIN.getType();
        detail.setBranchType(branchType);
        detail.setCountersign(buildCountersignInfo(task, processId));
        if (launchNode) {
            detail.setPlatforms(BeanUtils.toBean(
                    platformReviewMapper.selectByProcessAndBranch(processId, branchType), PlatformReviewItemDTO.class));
        }
        // 整改态实时读流程变量（BPMN 连线置位/清除）：搭配方案输出据此选路线，页面制作分发据此展示整改来源
        detail.setPageReworkMode(Boolean.TRUE.equals(runtimeService.getVariable(
                task.getProcessInstanceId(), "pageReworkMode")));
        detail.setPageReworkRoute(Convert.toStr(runtimeService.getVariable(
                task.getProcessInstanceId(), "pageReworkRoute"), ""));
        return detail;
    }

    private Task findWaitingVideoTask(String processInstanceId) {
        Map<String, Integer> videoStages = Map.of(
                NodeCodeConstants.VIDEO_SCRIPT_PRODUCTION, 1,
                NodeCodeConstants.VIDEO_SCRIPT_REVIEW, 2,
                NodeCodeConstants.VIDEO_PRODUCTION, 3,
                NodeCodeConstants.VIDEO_REVIEW, 4);
        return taskService.createTaskQuery().processInstanceId(processInstanceId).active().list().stream()
                .filter(videoTask -> videoStages.containsKey(videoTask.getFormKey()))
                .max(Comparator.comparingInt((Task videoTask) -> videoStages.get(videoTask.getFormKey()))
                        .thenComparing(videoTask -> videoTask.getCreateTime() != null
                                ? videoTask.getCreateTime() : new Date(0))
                        .thenComparing(Task::getId, Comparator.nullsLast(String::compareTo)))
                .orElse(null);
    }

    private boolean isLaunchNode(String nodeCode) {
        return NodeCodeConstants.PRODUCT_LAUNCH.equals(nodeCode)
                || NodeCodeConstants.MANUAL_PRODUCT_LAUNCH.equals(nodeCode);
    }

    /**
     * nodeCode → formcreate 表单 ID：约定 bpm_form.name = nodeCode，仅取启用表单（详设 §6.2）。
     * 直接回源 DB（表单量小），保证表单重部署后即时生效；§6.2 的 Redis 映射缓存需配合重部署 evict，列为后续优化。
     */
    private Long resolveFormId(String nodeCode) {
        return formService.getFormList().stream()
                .filter(form -> nodeCode.equals(form.getName())
                        && CommonStatusEnum.ENABLE.getStatus().equals(form.getStatus()))
                .map(BpmFormDO::getId)
                .findFirst().orElse(null);
    }

    /**
     * 会签读模型：审核人列表 + 本轮进度 + 本轮历史意见，供会签任务面板展示。
     * 本轮窗口与聚合一致——每轮恰好每位审核人落一条记录，按 id 升序后取末尾 size%total 条为进行中本轮。
     */
    @SuppressWarnings("unchecked")
    private CountersignInfoDTO buildCountersignInfo(Task task, Long processId) {
        String nodeCode = task.getFormKey();
        String reviewerVar;
        String mode;
        String aggregateVar;
        switch (nodeCode) {
            case NodeCodeConstants.STYLING_PLAN_REVIEW -> {
                reviewerVar = "stylingPlanReviewerIds";
                mode = "SEQUENTIAL";
                aggregateVar = "stylingPlanReviewAllApproved";
            }
            case NodeCodeConstants.PAGE_REVIEW -> {
                reviewerVar = "pageReviewerIds";
                mode = "PARALLEL";
                aggregateVar = "pageReviewAllApproved";
            }
            case NodeCodeConstants.MANUAL_PAGE_REVIEW -> {
                reviewerVar = "manualPageReviewerIds";
                mode = "PARALLEL";
                aggregateVar = "manualPageReviewAllApproved";
            }
            default -> {
                return null;
            }
        }
        List<Long> reviewerIds = (List<Long>) runtimeService.getVariable(task.getProcessInstanceId(), reviewerVar);
        if (reviewerIds == null) {
            reviewerIds = List.of();
        }
        int total = reviewerIds.size();
        List<LaunchTaskRecordDO> records = recordMapper.selectListByProcessIdAndNodeCode(processId, nodeCode);
        records.sort(Comparator.comparing(LaunchTaskRecordDO::getId));
        int completed = total == 0 ? 0 : records.size() % total;
        List<CountersignInfoDTO.Record> roundRecords = records.subList(records.size() - completed, records.size())
                .stream().map(record -> {
                    CountersignInfoDTO.Record item = new CountersignInfoDTO.Record();
                    item.setOperatorId(record.getOperatorId());
                    item.setDecision(record.getDecision());
                    item.setComment(record.getComment());
                    item.setCreateTime(record.getCreateTime());
                    return item;
                }).collect(Collectors.toList());

        CountersignInfoDTO info = new CountersignInfoDTO();
        info.setMode(mode);
        info.setReviewerIds(reviewerIds);
        info.setTotal(total);
        info.setCompleted(completed);
        info.setAllApproved((Boolean) runtimeService.getVariable(task.getProcessInstanceId(), aggregateVar));
        info.setRecords(roundRecords);
        return info;
    }

    @Override
    public Map<String, String> getRequirementVariables(Long processId) {
        return requirementService.getPromptVariables(processId);
    }

    /**
     * 对象级任务鉴权：已指派任务只允许指派人查看/办理；未指派任务沿用候选池语义，
     * 由接口权限约束（生产 BPMN 节点均显式指派）。
     */
    private void validateTaskOperator(Long userId, Task task) {
        String assignee = task.getAssignee();
        if (StrUtil.isNotBlank(assignee) && (userId == null || !String.valueOf(userId).equals(assignee))) {
            throw exception(TASK_NO_PERMISSION);
        }
    }

    @Override
    public void completeTask(Long userId, CompleteTaskReqDTO req) {
        RLock lock = redissonClient.getLock("flymoo:task:complete:" + req.getTaskId());
        if (!lock.tryLock()) {
            throw exception(TASK_PROCESSING);
        }
        try {
            Task task = taskService.createTaskQuery().taskId(req.getTaskId())
                    .processDefinitionKey(NodeCodeConstants.PROCESS_DEFINITION_KEY).singleResult();
            if (task == null) {
                throw exception(TASK_ALREADY_COMPLETED);
            }
            validateTaskOperator(userId, task);
            String nodeCode = task.getFormKey();
            Long processId = Convert.toLong(runtimeService.getVariable(
                    task.getProcessInstanceId(), NodeCodeConstants.VAR_PROCESS_ID));
            NodeHandler handler = nodeHandlerFactory.get(nodeCode);
            handler.validate(userId, task, req);
            requirementService.validateFormData(req.getFormData());
            txService.doComplete(userId, processId, task, handler, req);
        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

}