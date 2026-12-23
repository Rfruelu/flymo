package cn.iocoder.flymo.module.flymoo.service.ledger;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.flymo.framework.common.pojo.PageResult;
import cn.iocoder.flymo.module.flymoo.controller.admin.ledger.vo.LaunchLedgerPageReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.ledger.vo.LaunchLedgerRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.ledger.vo.LedgerActiveTaskDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.ledger.vo.LedgerAiTaskDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.ledger.vo.LedgerRejectInfoDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationTaskDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.process.LaunchProcessDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.style.LaunchStyleDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.task.LaunchNodeOutputDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.task.LaunchNodePlanDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.task.LaunchTaskRecordDO;
import cn.iocoder.flymo.module.flymoo.dal.mysql.aigeneration.AiGenerationTaskMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.process.LaunchProcessMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.style.LaunchStyleMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.task.LaunchNodeOutputMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.task.LaunchNodePlanMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.task.LaunchTaskRecordMapper;
import cn.iocoder.flymo.module.flymoo.enums.AiGenTypeEnum;
import cn.iocoder.flymo.module.flymoo.enums.AiGenerationStatusEnum;
import cn.iocoder.flymo.module.flymoo.enums.LaunchProcessStatusEnum;
import cn.iocoder.flymo.module.flymoo.enums.NodeCodeConstants;
import cn.iocoder.flymo.module.flymoo.enums.NodeDecisionConstants;
import jakarta.annotation.Resource;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.TaskService;
import org.flowable.task.api.Task;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 款号全链路进度台账实现：只读查询，不修改 Flowable 流程定义、不写任何业务表
 */
@Service
@Validated
public class LaunchLedgerServiceImpl implements LaunchLedgerService {

    private static final String VAR_VIDEO_REVIEW_APPROVED = "videoReviewApproved";
    private static final String FORM_KEY_EXTERNAL_ORDER_NO = "externalOrderNo";

    @Resource
    private TaskService taskService;

    @Resource
    private RuntimeService runtimeService;

    @Resource
    private LaunchProcessMapper processMapper;

    @Resource
    private LaunchStyleMapper styleMapper;

    @Resource
    private LaunchTaskRecordMapper recordMapper;

    @Resource
    private LaunchNodePlanMapper nodePlanMapper;

    @Resource
    private LaunchNodeOutputMapper nodeOutputMapper;

    @Resource
    private AiGenerationTaskMapper aiTaskMapper;

    @Override
    public PageResult<LaunchLedgerRespDTO> getLedgerPage(LaunchLedgerPageReqDTO req) {
        List<LaunchProcessDO> processes = processMapper.selectListForLedger(
                req.getBusinessKey(), req.getDevelopYear(), req.getSeason(),
                req.getMainPlatform(), req.getStatus());
        if (processes == null || processes.isEmpty()) {
            return PageResult.empty();
        }
        LocalDateTime now = LocalDateTime.now();
        List<Long> processIds = processes.stream().map(LaunchProcessDO::getId).filter(Objects::nonNull).toList();
        if (processIds.isEmpty()) {
            return PageResult.empty();
        }
        Map<Long, LaunchProcessDO> processMap = processes.stream()
                .filter(process -> process.getId() != null)
                .collect(Collectors.toMap(LaunchProcessDO::getId, Function.identity(), (first, second) -> first));
        Map<String, LaunchProcessDO> processByInstanceId = processes.stream()
                .filter(process -> StrUtil.isNotBlank(process.getProcessInstanceId()))
                .collect(Collectors.toMap(LaunchProcessDO::getProcessInstanceId, Function.identity(),
                        (first, second) -> first));

        List<LaunchStyleDO> styles = styleMapper.selectListByProcessIds(processIds);
        Map<Long, List<LaunchStyleDO>> stylesByProcess = new HashMap<>();
        if (styles != null) {
            for (LaunchStyleDO style : styles) {
                if (style == null || style.getProcessId() == null || Boolean.TRUE.equals(style.getDeleted())) {
                    continue;
                }
                stylesByProcess.computeIfAbsent(style.getProcessId(), key -> new ArrayList<>()).add(style);
            }
        }
        for (List<LaunchStyleDO> styleList : stylesByProcess.values()) {
            styleList.sort(Comparator.comparing((LaunchStyleDO style) -> style.getSort() == null
                            ? Integer.MAX_VALUE : style.getSort())
                    .thenComparing(LaunchStyleDO::getId, Comparator.nullsLast(Long::compareTo)));
        }
        Map<String, Set<Long>> runningStyleProcesses = buildRunningStyleProcesses(processMap, stylesByProcess);

        Map<Long, List<Task>> tasksByProcessId = loadActiveTasksByProcess(processByInstanceId);
        Map<String, LaunchNodePlanDO> planMap = loadPlanMap(processIds);
        Map<Long, List<LaunchTaskRecordDO>> recordsByProcess = loadRecordsByProcess(processIds);
        Map<String, Integer> outputCounts = loadOutputCounts(processIds);
        Map<Long, List<AiGenerationTaskDO>> aiTasksByProcess = loadAiTasksByProcess(processIds);

        List<LaunchLedgerRespDTO> rows = new ArrayList<>();
        for (LaunchProcessDO process : processes) {
            if (process == null || process.getId() == null) {
                continue;
            }
            List<LaunchStyleDO> processStyles = stylesByProcess.getOrDefault(process.getId(), List.of());
            if (processStyles.isEmpty()) {
                rows.add(buildRow(process, null, now, processMap, runningStyleProcesses, tasksByProcessId,
                        planMap, recordsByProcess, outputCounts, aiTasksByProcess));
            } else {
                for (LaunchStyleDO style : processStyles) {
                    rows.add(buildRow(process, style, now, processMap, runningStyleProcesses, tasksByProcessId,
                            planMap, recordsByProcess, outputCounts, aiTasksByProcess));
                }
            }
        }
        List<LaunchLedgerRespDTO> filtered = rows.stream()
                .filter(row -> matches(row, req))
                .sorted(Comparator.comparing(LaunchLedgerRespDTO::getProcessId, Comparator.reverseOrder())
                        .thenComparing(row -> row.getSort() == null ? Integer.MAX_VALUE : row.getSort())
                        .thenComparing(LaunchLedgerRespDTO::getStyleId, Comparator.nullsLast(Long::compareTo)))
                .collect(Collectors.toList());
        return paginate(filtered, req.getPageNo(), req.getPageSize());
    }

    private Map<String, Set<Long>> buildRunningStyleProcesses(Map<Long, LaunchProcessDO> processMap,
                                                              Map<Long, List<LaunchStyleDO>> stylesByProcess) {
        Map<String, Set<Long>> keyToProcesses = new LinkedHashMap<>();
        for (LaunchProcessDO process : processMap.values()) {
            if (!LaunchProcessStatusEnum.RUNNING.getStatus().equals(process.getStatus())) {
                continue;
            }
            for (LaunchStyleDO style : stylesByProcess.getOrDefault(process.getId(), List.of())) {
                keyToProcesses.computeIfAbsent(naturalKey(style.getStyleNo(), style.getColor()),
                        key -> new LinkedHashSet<>()).add(process.getId());
            }
        }
        return keyToProcesses;
    }

    private Map<Long, List<Task>> loadActiveTasksByProcess(Map<String, LaunchProcessDO> processByInstanceId) {
        Map<Long, List<Task>> tasksByProcessId = new HashMap<>();
        List<Task> activeTasks = taskService.createTaskQuery()
                .processDefinitionKey(NodeCodeConstants.PROCESS_DEFINITION_KEY)
                .active()
                .list();
        if (activeTasks == null) {
            return tasksByProcessId;
        }
        for (Task task : activeTasks) {
            if (task == null || StrUtil.isBlank(task.getProcessInstanceId())) {
                continue;
            }
            LaunchProcessDO process = processByInstanceId.get(task.getProcessInstanceId());
            if (process != null) {
                tasksByProcessId.computeIfAbsent(process.getId(), key -> new ArrayList<>()).add(task);
            }
        }
        for (List<Task> taskList : tasksByProcessId.values()) {
            taskList.sort(Comparator.comparing((Task task) -> task.getCreateTime() == null
                            ? new Date(Long.MAX_VALUE) : task.getCreateTime())
                    .thenComparing(Task::getId, Comparator.nullsLast(String::compareTo)));
        }
        return tasksByProcessId;
    }

    private Map<String, LaunchNodePlanDO> loadPlanMap(List<Long> processIds) {
        List<LaunchNodePlanDO> plans = nodePlanMapper.selectListByProcessIds(processIds);
        if (plans == null) {
            return Map.of();
        }
        return plans.stream()
                .filter(plan -> plan != null && plan.getProcessId() != null && plan.getNodeCode() != null)
                .collect(Collectors.toMap(plan -> planKey(plan.getProcessId(), plan.getNodeCode()),
                        Function.identity(), (first, second) -> first));
    }

    private Map<Long, List<LaunchTaskRecordDO>> loadRecordsByProcess(List<Long> processIds) {
        List<LaunchTaskRecordDO> records = recordMapper.selectListByProcessIds(processIds);
        Map<Long, List<LaunchTaskRecordDO>> result = new HashMap<>();
        if (records != null) {
            for (LaunchTaskRecordDO record : records) {
                if (record == null || record.getProcessId() == null) {
                    continue;
                }
                result.computeIfAbsent(record.getProcessId(), key -> new ArrayList<>()).add(record);
            }
        }
        for (List<LaunchTaskRecordDO> recordList : result.values()) {
            recordList.sort(Comparator.comparing(LaunchTaskRecordDO::getId,
                    Comparator.nullsFirst(Long::compareTo)));
        }
        return result;
    }

    private Map<String, Integer> loadOutputCounts(List<Long> processIds) {
        List<LaunchNodeOutputDO> outputs = nodeOutputMapper.selectListByProcessIds(processIds);
        Map<String, Integer> counts = new HashMap<>();
        if (outputs != null) {
            for (LaunchNodeOutputDO output : outputs) {
                if (output == null || output.getProcessId() == null) {
                    continue;
                }
                long styleId = output.getStyleId() == null ? 0L : output.getStyleId();
                counts.merge(processKey(output.getProcessId(), styleId), 1, Integer::sum);
            }
        }
        return counts;
    }

    private Map<Long, List<AiGenerationTaskDO>> loadAiTasksByProcess(List<Long> processIds) {
        List<AiGenerationTaskDO> tasks = aiTaskMapper.selectListByProcessIds(processIds);
        Map<Long, List<AiGenerationTaskDO>> result = new HashMap<>();
        if (tasks != null) {
            for (AiGenerationTaskDO task : tasks) {
                if (task == null || task.getProcessId() == null) {
                    continue;
                }
                result.computeIfAbsent(task.getProcessId(), key -> new ArrayList<>()).add(task);
            }
        }
        for (List<AiGenerationTaskDO> taskList : result.values()) {
            taskList.sort(Comparator.comparing(AiGenerationTaskDO::getId,
                    Comparator.nullsLast(Comparator.reverseOrder())));
        }
        return result;
    }

    private LaunchLedgerRespDTO buildRow(LaunchProcessDO process, LaunchStyleDO style, LocalDateTime now,
                                         Map<Long, LaunchProcessDO> processMap,
                                         Map<String, Set<Long>> runningStyleProcesses,
                                         Map<Long, List<Task>> tasksByProcessId,
                                         Map<String, LaunchNodePlanDO> planMap,
                                         Map<Long, List<LaunchTaskRecordDO>> recordsByProcess,
                                         Map<String, Integer> outputCounts,
                                         Map<Long, List<AiGenerationTaskDO>> aiTasksByProcess) {
        LaunchLedgerRespDTO row = new LaunchLedgerRespDTO();
        row.setProcessId(process.getId());
        row.setBusinessKey(process.getBusinessKey());
        row.setDevelopYear(process.getDevelopYear());
        row.setSeason(process.getSeason());
        row.setMainPlatform(process.getMainPlatform());
        row.setKeyStyle(process.getKeyStyle());
        row.setProcessStatus(process.getStatus());
        row.setProcessStatusName(processStatusName(process.getStatus()));
        row.setProcessCreateTime(process.getCreateTime());
        row.setStyleId(style != null && style.getId() != null ? style.getId() : 0L);
        row.setStyleNo(style != null ? StrUtil.nullToEmpty(style.getStyleNo()) : "");
        row.setStyleName(style != null ? StrUtil.nullToEmpty(style.getStyleName()) : "");
        row.setColor(style != null ? StrUtil.nullToEmpty(style.getColor()) : "");
        row.setSort(style != null ? style.getSort() : null);

        List<Task> activeTasks = tasksByProcessId.getOrDefault(process.getId(), List.of());
        boolean hasLaunchTask = activeTasks.stream().anyMatch(task -> isLaunchNode(task.getFormKey()));
        boolean videoApproved = !hasLaunchTask || Boolean.TRUE.equals(runtimeService.getVariable(
                process.getProcessInstanceId(), VAR_VIDEO_REVIEW_APPROVED));
        List<LedgerActiveTaskDTO> taskItems = activeTasks.stream()
                .map(task -> toTaskItem(task, process.getId(), planMap, videoApproved, now))
                .collect(Collectors.toList());
        row.setActiveTasks(taskItems);
        row.setFrozen(taskItems.stream().anyMatch(item -> Boolean.TRUE.equals(item.getFrozen())));
        if (!taskItems.isEmpty()) {
            LedgerActiveTaskDTO primary = taskItems.get(0);
            row.setCurrentTaskId(primary.getTaskId());
            row.setCurrentNodeCode(primary.getNodeCode());
            row.setCurrentNodeName(primary.getNodeName());
            row.setAssigneeId(primary.getAssigneeId());
            row.setStayMinutes(primary.getStayMinutes());
            row.setPlanEndTime(primary.getPlanEndTime());
            row.setOverdue(primary.getOverdue());
        } else {
            row.setOverdue(false);
        }

        List<LaunchTaskRecordDO> records = recordsByProcess.getOrDefault(process.getId(), List.of());
        row.setLastReject(findLatestReject(records));
        row.setExternalOrderNo(findExternalOrderNo(records));

        if (style != null) {
            String key = naturalKey(style.getStyleNo(), style.getColor());
            Set<Long> conflictIds = LaunchProcessStatusEnum.RUNNING.getStatus().equals(process.getStatus())
                    ? runningStyleProcesses.get(key) : null;
            fillConflict(row, key, conflictIds, processMap);
        } else {
            row.setConflict(false);
        }

        row.setOutputCount(outputCounts.getOrDefault(processKey(process.getId(), row.getStyleId()), 0));
        fillAiTasks(row, aiTasksByProcess.getOrDefault(process.getId(), List.of()));
        return row;
    }

    private LedgerActiveTaskDTO toTaskItem(Task task, Long processId, Map<String, LaunchNodePlanDO> planMap,
                                           boolean videoApproved, LocalDateTime now) {
        LedgerActiveTaskDTO item = new LedgerActiveTaskDTO();
        item.setTaskId(task.getId());
        item.setNodeCode(task.getFormKey());
        item.setNodeName(task.getName());
        item.setAssigneeId(parseLong(task.getAssignee()));
        LocalDateTime createTime = toLocalDateTime(task.getCreateTime());
        item.setCreateTime(createTime);
        LaunchNodePlanDO plan = planMap.get(planKey(processId, task.getFormKey()));
        LocalDateTime planEndTime = plan != null ? plan.getPlanEndTime() : null;
        item.setPlanEndTime(planEndTime);
        item.setOverdue(planEndTime != null && planEndTime.isBefore(now));
        item.setStayMinutes(createTime == null ? null : Math.max(0, Duration.between(createTime, now).toMinutes()));
        item.setFrozen(isLaunchNode(task.getFormKey()) && !videoApproved);
        return item;
    }

    private LedgerRejectInfoDTO findLatestReject(List<LaunchTaskRecordDO> records) {
        LaunchTaskRecordDO latest = null;
        for (LaunchTaskRecordDO record : records) {
            if (record == null || StrUtil.isBlank(record.getDecision())) {
                continue;
            }
            if (!NodeDecisionConstants.APPROVE.equals(record.getDecision())) {
                latest = record;
            }
        }
        if (latest == null) {
            return null;
        }
        LedgerRejectInfoDTO reject = new LedgerRejectInfoDTO();
        reject.setNodeCode(latest.getNodeCode());
        reject.setDecision(latest.getDecision());
        reject.setComment(latest.getComment());
        reject.setOperatorId(latest.getOperatorId());
        reject.setCreateTime(latest.getCreateTime());
        return reject;
    }

    private String findExternalOrderNo(List<LaunchTaskRecordDO> records) {
        for (int i = records.size() - 1; i >= 0; i--) {
            LaunchTaskRecordDO record = records.get(i);
            if (record == null || record.getFormData() == null) {
                continue;
            }
            Object value = record.getFormData().get(FORM_KEY_EXTERNAL_ORDER_NO);
            if (value != null && StrUtil.isNotBlank(String.valueOf(value))) {
                return String.valueOf(value);
            }
        }
        return null;
    }

    private void fillConflict(LaunchLedgerRespDTO row, String key, Set<Long> conflictIds,
                              Map<Long, LaunchProcessDO> processMap) {
        if (conflictIds == null || conflictIds.size() <= 1) {
            row.setConflict(false);
            return;
        }
        List<Long> sortedIds = conflictIds.stream().sorted().toList();
        List<String> businessKeys = sortedIds.stream()
                .map(processMap::get)
                .filter(Objects::nonNull)
                .map(LaunchProcessDO::getBusinessKey)
                .filter(StrUtil::isNotBlank)
                .sorted()
                .toList();
        row.setConflict(true);
        row.setConflictProcessIds(sortedIds);
        row.setConflictBusinessKeys(businessKeys);
        row.setConflictMessage("款号+颜色在 " + sortedIds.size() + " 个进行中流程中重复："
                + String.join("、", businessKeys) + "（" + key.replace('\u0000', ' ') + "）");
    }

    private void fillAiTasks(LaunchLedgerRespDTO row, List<AiGenerationTaskDO> processAiTasks) {
        long rowStyleId = row.getStyleId() == null ? 0L : row.getStyleId();
        List<AiGenerationTaskDO> matched = processAiTasks.stream()
                .filter(task -> styleIdOf(task) == rowStyleId || (rowStyleId != 0L && styleIdOf(task) == 0L))
                .collect(Collectors.toList());
        List<LedgerAiTaskDTO> items = matched.stream().map(this::toAiTaskItem).collect(Collectors.toList());
        row.setAiTasks(items);
        row.setAiTaskCount(items.size());
        row.setAiRunningCount((int) matched.stream()
                .filter(task -> AiGenerationStatusEnum.PENDING.getStatus().equals(task.getStatus())
                        || AiGenerationStatusEnum.RUNNING.getStatus().equals(task.getStatus()))
                .count());
        row.setAiFailedCount((int) matched.stream()
                .filter(task -> AiGenerationStatusEnum.FAILED.getStatus().equals(task.getStatus())
                        || AiGenerationStatusEnum.OUTCOME_UNKNOWN.getStatus().equals(task.getStatus()))
                .count());
    }

    private LedgerAiTaskDTO toAiTaskItem(AiGenerationTaskDO task) {
        LedgerAiTaskDTO item = new LedgerAiTaskDTO();
        item.setId(task.getId());
        item.setNodeCode(task.getNodeCode());
        item.setStyleId(styleIdOf(task));
        item.setGenType(task.getGenType());
        AiGenTypeEnum genType = AiGenTypeEnum.typeOf(task.getGenType());
        item.setGenTypeName(genType != null ? genType.getName() : null);
        item.setStatus(task.getStatus());
        item.setStatusName(aiStatusName(task.getStatus()));
        item.setErrorMsg(task.getErrorMsg());
        item.setCreateTime(task.getCreateTime());
        item.setUpdateTime(task.getUpdateTime());
        return item;
    }

    private long styleIdOf(AiGenerationTaskDO task) {
        return task.getStyleId() == null ? 0L : task.getStyleId();
    }

    private boolean matches(LaunchLedgerRespDTO row, LaunchLedgerPageReqDTO req) {
        if (StrUtil.isNotBlank(req.getStyleNo())
                && !StrUtil.containsIgnoreCase(row.getStyleNo(), req.getStyleNo())) {
            return false;
        }
        if (StrUtil.isNotBlank(req.getColor())
                && !StrUtil.containsIgnoreCase(row.getColor(), req.getColor())) {
            return false;
        }
        if (StrUtil.isNotBlank(req.getNodeCode())) {
            List<LedgerActiveTaskDTO> activeTasks = row.getActiveTasks();
            boolean nodeMatched = activeTasks != null && activeTasks.stream()
                    .anyMatch(task -> req.getNodeCode().equals(task.getNodeCode()));
            if (!nodeMatched) {
                return false;
            }
        }
        if (Boolean.TRUE.equals(req.getOnlyOverdue()) && !Boolean.TRUE.equals(row.getOverdue())) {
            return false;
        }
        if (Boolean.TRUE.equals(req.getConflictOnly()) && !Boolean.TRUE.equals(row.getConflict())) {
            return false;
        }
        return true;
    }

    private PageResult<LaunchLedgerRespDTO> paginate(List<LaunchLedgerRespDTO> list, Integer pageNo,
                                                     Integer pageSize) {
        int total = list.size();
        if (Objects.equals(pageSize, -1)) {
            return new PageResult<>(list, (long) total);
        }
        int safePageNo = pageNo == null ? 1 : pageNo;
        int safePageSize = pageSize == null ? 10 : pageSize;
        int from = Math.max(0, (safePageNo - 1) * safePageSize);
        int to = Math.min(total, from + safePageSize);
        return new PageResult<>(from < to ? list.subList(from, to) : List.of(), (long) total);
    }

    private static boolean isLaunchNode(String nodeCode) {
        return NodeCodeConstants.PRODUCT_LAUNCH.equals(nodeCode)
                || NodeCodeConstants.MANUAL_PRODUCT_LAUNCH.equals(nodeCode);
    }

    private static LocalDateTime toLocalDateTime(Date date) {
        return date == null ? null : LocalDateTime.ofInstant(date.toInstant(), ZoneId.systemDefault());
    }

    private static Long parseLong(String value) {
        if (StrUtil.isBlank(value)) {
            return null;
        }
        try {
            return Long.valueOf(value.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String planKey(Long processId, String nodeCode) {
        return processId + ":" + nodeCode;
    }

    private static String processKey(Long processId, long styleId) {
        return processId + ":" + styleId;
    }

    private static String naturalKey(String styleNo, String color) {
        return StrUtil.nullToEmpty(styleNo) + "\u0000" + StrUtil.nullToEmpty(color);
    }

    private static String processStatusName(Integer status) {
        for (LaunchProcessStatusEnum value : LaunchProcessStatusEnum.values()) {
            if (value.getStatus().equals(status)) {
                return value.getName();
            }
        }
        return null;
    }

    private static String aiStatusName(Integer status) {
        for (AiGenerationStatusEnum value : AiGenerationStatusEnum.values()) {
            if (value.getStatus().equals(status)) {
                return value.getName();
            }
        }
        return null;
    }

}
