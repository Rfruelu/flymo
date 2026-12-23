package cn.iocoder.flymo.module.flymoo.service.report;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.flymo.module.flymoo.controller.admin.report.vo.LaunchEfficiencyOverdueNodeDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.report.vo.LaunchEfficiencyReportReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.report.vo.LaunchEfficiencyReportRespDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationCallDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationTaskDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.process.LaunchProcessDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.sample.SampleDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.sample.SampleFlowDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.sample.SampleInventoryDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.sample.SampleInventoryItemDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.style.LaunchStyleDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.task.LaunchNodePlanDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.task.LaunchTaskRecordDO;
import cn.iocoder.flymo.module.flymoo.dal.mysql.aigeneration.AiGenerationCallMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.aigeneration.AiGenerationTaskMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.process.LaunchProcessMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.sample.SampleFlowMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.sample.SampleInventoryItemMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.sample.SampleInventoryMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.sample.SampleMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.style.LaunchStyleMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.task.LaunchNodePlanMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.task.LaunchTaskRecordMapper;
import cn.iocoder.flymo.module.flymoo.enums.AiGenerationStatusEnum;
import cn.iocoder.flymo.module.flymoo.enums.LaunchProcessStatusEnum;
import cn.iocoder.flymo.module.flymoo.enums.SampleActionEnum;
import cn.iocoder.flymo.module.flymoo.enums.SampleDiffTypeEnum;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * 上新效率日报实现：按自然日 [00:00, 次日 00:00) 事件时间只读聚合
 */
@Service
@Validated
public class LaunchEfficiencyReportServiceImpl implements LaunchEfficiencyReportService {

    private static final int OVERDUE_NODE_TOP_N = 10;

    @Resource
    private LaunchProcessMapper processMapper;

    @Resource
    private LaunchStyleMapper styleMapper;

    @Resource
    private LaunchTaskRecordMapper recordMapper;

    @Resource
    private LaunchNodePlanMapper nodePlanMapper;

    @Resource
    private AiGenerationTaskMapper aiTaskMapper;

    @Resource
    private AiGenerationCallMapper aiCallMapper;

    @Resource
    private SampleMapper sampleMapper;

    @Resource
    private SampleFlowMapper sampleFlowMapper;

    @Resource
    private SampleInventoryMapper sampleInventoryMapper;

    @Resource
    private SampleInventoryItemMapper sampleInventoryItemMapper;

    @Override
    public LaunchEfficiencyReportRespDTO getReport(LaunchEfficiencyReportReqDTO req) {
        LocalDate reportDate = req.getReportDate() != null ? req.getReportDate() : LocalDate.now();
        LocalDateTime start = reportDate.atStartOfDay();
        LocalDateTime end = start.plusDays(1);
        LocalDateTime now = LocalDateTime.now();
        LaunchEfficiencyReportRespDTO resp = emptyReport(reportDate);

        List<LaunchProcessDO> processes = processMapper.selectListForLedger(
                req.getBusinessKey(), null, null, null, null);
        if (processes == null) {
            processes = List.of();
        }
        List<Long> candidateProcessIds = processes.stream()
                .map(LaunchProcessDO::getId).filter(Objects::nonNull).distinct().collect(Collectors.toList());
        List<LaunchStyleDO> allStyles = styleMapper.selectListByProcessIds(candidateProcessIds);
        if (allStyles == null) {
            allStyles = List.of();
        }
        boolean hasStyleFilter = StrUtil.isNotBlank(req.getStyleNo()) || StrUtil.isNotBlank(req.getColor());

        List<LaunchStyleDO> matchedStyles;
        if (hasStyleFilter) {
            matchedStyles = allStyles.stream()
                    .filter(style -> matchesStyle(style, req.getStyleNo(), req.getColor()))
                    .collect(Collectors.toList());
            Set<Long> matchedProcessIds = matchedStyles.stream()
                    .map(LaunchStyleDO::getProcessId).filter(Objects::nonNull).collect(Collectors.toSet());
            processes = processes.stream()
                    .filter(process -> process.getId() != null && matchedProcessIds.contains(process.getId()))
                    .collect(Collectors.toList());
        } else {
            matchedStyles = allStyles;
        }
        List<Long> processIds = processes.stream()
                .map(LaunchProcessDO::getId).filter(Objects::nonNull).distinct().collect(Collectors.toList());

        // 款式数 + 样衣筛选口径：无任何筛选=全量样衣；有 businessKey/款号/颜色筛选=限定到对应款式集合
        boolean scoped = StrUtil.isNotBlank(req.getBusinessKey()) || hasStyleFilter;
        Set<Long> styleScope = null;
        Long styleCount;
        if (hasStyleFilter) {
            styleScope = matchedStyles.stream()
                    .map(LaunchStyleDO::getId).filter(Objects::nonNull).collect(Collectors.toSet());
            styleCount = (long) matchedStyles.size();
        } else if (scoped) {
            styleScope = allStyles.stream()
                    .map(LaunchStyleDO::getId).filter(Objects::nonNull).collect(Collectors.toSet());
            styleCount = (long) allStyles.size();
        } else {
            styleCount = (long) allStyles.size();
        }
        resp.setStyleCount(styleCount);

        // ===== 流程与节点 =====
        Predicate<LocalDateTime> inDay = time -> time != null && !time.isBefore(start) && time.isBefore(end);
        long started = 0L;
        long completed = 0L;
        for (LaunchProcessDO process : processes) {
            if (process == null) {
                continue;
            }
            if (inDay.test(process.getCreateTime())) {
                started++;
            }
            if (LaunchProcessStatusEnum.COMPLETED.getStatus().equals(process.getStatus())
                    && inDay.test(process.getUpdateTime())) {
                completed++;
            }
        }
        resp.setStartedProcessCount(started);
        resp.setCompletedProcessCount(completed);

        List<LaunchTaskRecordDO> records = recordMapper.selectListByProcessIdsAndCreateTimeBetween(
                processIds, start, end);
        if (records == null) {
            records = List.of();
        }
        resp.setTaskRecordCount((long) records.size());
        Set<Long> operators = records.stream()
                .map(LaunchTaskRecordDO::getOperatorId).filter(Objects::nonNull).collect(Collectors.toSet());
        resp.setOperatorCount((long) operators.size());
        resp.setAvgTransferMinutes(averageTransferMinutes(records));

        fillOverdue(resp, processIds, end, now);

        // ===== AI 产出 =====
        List<AiGenerationTaskDO> tasks = aiTaskMapper.selectListByProcessIds(processIds);
        if (tasks == null) {
            tasks = List.of();
        }
        Set<Long> allTaskIds = tasks.stream()
                .map(AiGenerationTaskDO::getId).filter(Objects::nonNull).collect(Collectors.toSet());
        long aiTotal = 0L, aiSuccess = 0L, aiFailed = 0L, aiUnknown = 0L, aiCanceled = 0L, aiRunning = 0L;
        for (AiGenerationTaskDO task : tasks) {
            if (task == null || !inDay.test(task.getCreateTime())) {
                continue;
            }
            aiTotal++;
            Integer status = task.getStatus();
            if (AiGenerationStatusEnum.SUCCEEDED.getStatus().equals(status)) {
                aiSuccess++;
            } else if (AiGenerationStatusEnum.FAILED.getStatus().equals(status)) {
                aiFailed++;
            } else if (AiGenerationStatusEnum.OUTCOME_UNKNOWN.getStatus().equals(status)) {
                aiUnknown++;
            } else if (AiGenerationStatusEnum.CANCELED.getStatus().equals(status)) {
                aiCanceled++;
            } else if (AiGenerationStatusEnum.PENDING.getStatus().equals(status)
                    || AiGenerationStatusEnum.RUNNING.getStatus().equals(status)) {
                aiRunning++;
            }
        }
        resp.setAiTaskCount(aiTotal);
        resp.setAiSuccessCount(aiSuccess);
        resp.setAiFailedCount(aiFailed);
        resp.setAiOutcomeUnknownCount(aiUnknown);
        resp.setAiCanceledCount(aiCanceled);
        resp.setAiRunningCount(aiRunning);
        resp.setAiSuccessRate(aiTotal > 0
                ? BigDecimal.valueOf(aiSuccess).multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(aiTotal), 1, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(1, RoundingMode.HALF_UP));

        long callTotal = 0L, callSuccess = 0L, callFailed = 0L, callUnknown = 0L, callStarted = 0L;
        if (!allTaskIds.isEmpty()) {
            List<AiGenerationCallDO> calls = aiCallMapper.selectListByCreateTimeBetween(start, end);
            if (calls != null) {
                for (AiGenerationCallDO call : calls) {
                    if (call == null || call.getTaskId() == null || !allTaskIds.contains(call.getTaskId())) {
                        continue;
                    }
                    callTotal++;
                    String status = call.getStatus();
                    if (AiGenerationCallDO.STATUS_SUCCEEDED.equals(status)) {
                        callSuccess++;
                    } else if (AiGenerationCallDO.STATUS_FAILED.equals(status)) {
                        callFailed++;
                    } else if (AiGenerationCallDO.STATUS_OUTCOME_UNKNOWN.equals(status)) {
                        callUnknown++;
                    } else if (AiGenerationCallDO.STATUS_STARTED.equals(status)) {
                        callStarted++;
                    }
                }
            }
        }
        resp.setAiCallCount(callTotal);
        resp.setAiCallSuccessCount(callSuccess);
        resp.setAiCallFailedCount(callFailed);
        resp.setAiCallOutcomeUnknownCount(callUnknown);
        resp.setAiCallStartedCount(callStarted);

        // ===== 样衣 =====
        fillSamples(resp, styleScope, start, end, now);
        return resp;
    }

    private void fillOverdue(LaunchEfficiencyReportRespDTO resp, List<Long> processIds,
                             LocalDateTime dayEnd, LocalDateTime now) {
        LocalDateTime cutoff = dayEnd.isAfter(now) ? now : dayEnd;
        List<LaunchNodePlanDO> plans = processIds.isEmpty() ? List.of()
                : nodePlanMapper.selectListByProcessIds(processIds);
        if (plans == null) {
            plans = List.of();
        }
        Map<String, long[]> grouped = new HashMap<>();
        long overdueTotal = 0L;
        for (LaunchNodePlanDO plan : plans) {
            if (plan == null || plan.getNodeCode() == null || plan.getPlanEndTime() == null) {
                continue;
            }
            if (!plan.getPlanEndTime().isBefore(cutoff)) {
                continue;
            }
            overdueTotal++;
            long minutes = Math.max(0L, Duration.between(plan.getPlanEndTime(), cutoff).toMinutes());
            long[] acc = grouped.computeIfAbsent(plan.getNodeCode(), key -> new long[2]);
            acc[0]++;
            acc[1] = Math.max(acc[1], minutes);
        }
        resp.setOverdueNodeCount(overdueTotal);
        List<LaunchEfficiencyOverdueNodeDTO> top = new ArrayList<>();
        for (Map.Entry<String, long[]> entry : grouped.entrySet()) {
            top.add(LaunchEfficiencyOverdueNodeDTO.builder()
                    .nodeCode(entry.getKey())
                    .overdueCount(entry.getValue()[0])
                    .maxOverdueMinutes(entry.getValue()[1])
                    .build());
        }
        top.sort(Comparator.comparing(LaunchEfficiencyOverdueNodeDTO::getOverdueCount,
                        Comparator.reverseOrder())
                .thenComparing(LaunchEfficiencyOverdueNodeDTO::getMaxOverdueMinutes,
                        Comparator.reverseOrder())
                .thenComparing(LaunchEfficiencyOverdueNodeDTO::getNodeCode));
        resp.setOverdueNodes(top.size() > OVERDUE_NODE_TOP_N
                ? new ArrayList<>(top.subList(0, OVERDUE_NODE_TOP_N)) : top);
    }

    private void fillSamples(LaunchEfficiencyReportRespDTO resp, Set<Long> styleScope,
                             LocalDateTime start, LocalDateTime end, LocalDateTime now) {
        Set<Long> scopedSampleIds = null;
        if (styleScope != null) {
            List<SampleDO> samples = sampleMapper.selectListByStyleIds(styleScope);
            scopedSampleIds = samples == null ? Set.of() : samples.stream()
                    .map(SampleDO::getId).filter(Objects::nonNull).collect(Collectors.toSet());
        }

        List<SampleFlowDO> flows = sampleFlowMapper.selectListByCreateTimeBetween(start, end);
        long borrow = 0L, returned = 0L, returnBoard = 0L;
        if (flows != null) {
            for (SampleFlowDO flow : flows) {
                if (flow == null) {
                    continue;
                }
                if (scopedSampleIds != null && !scopedSampleIds.contains(flow.getSampleId())) {
                    continue;
                }
                String action = flow.getAction();
                if (SampleActionEnum.BORROW.getAction().equals(action)) {
                    borrow++;
                } else if (SampleActionEnum.RETURN.getAction().equals(action)) {
                    returned++;
                } else if (SampleActionEnum.RETURN_BOARD.getAction().equals(action)) {
                    returnBoard++;
                }
            }
        }
        resp.setSampleBorrowCount(borrow);
        resp.setSampleReturnCount(returned);
        resp.setSampleReturnBoardCount(returnBoard);

        List<SampleDO> overdue = sampleMapper.selectListOverdue(styleScope, now);
        resp.setSampleOverdueCount(overdue == null ? 0L : (long) overdue.size());

        List<SampleInventoryDO> inventories = sampleInventoryMapper.selectListCompletedBetween(start, end);
        long inventoryCompleted = 0L, inventoryDiff = 0L;
        if (inventories != null && !inventories.isEmpty()) {
            List<Long> inventoryIds = inventories.stream()
                    .map(SampleInventoryDO::getId).filter(Objects::nonNull).collect(Collectors.toList());
            if (styleScope == null) {
                inventoryCompleted = inventories.size();
                List<SampleInventoryItemDO> items = sampleInventoryItemMapper.selectListByInventoryIds(inventoryIds);
                if (items != null) {
                    inventoryDiff = items.stream()
                            .filter(LaunchEfficiencyReportServiceImpl::isDiffItem)
                            .count();
                }
            } else if (scopedSampleIds != null && !scopedSampleIds.isEmpty()) {
                List<SampleInventoryItemDO> items = sampleInventoryItemMapper.selectListByInventoryIds(inventoryIds);
                Set<Long> countedInventories = new HashSet<>();
                if (items != null) {
                    for (SampleInventoryItemDO item : items) {
                        if (item == null || !scopedSampleIds.contains(item.getSampleId())) {
                            continue;
                        }
                        if (item.getInventoryId() != null) {
                            countedInventories.add(item.getInventoryId());
                        }
                        if (isDiffItem(item)) {
                            inventoryDiff++;
                        }
                    }
                }
                inventoryCompleted = countedInventories.size();
            }
        }
        resp.setInventoryCompletedCount(inventoryCompleted);
        resp.setInventoryDiffCount(inventoryDiff);
    }

    private static boolean isDiffItem(SampleInventoryItemDO item) {
        return item != null
                && StrUtil.isNotBlank(item.getDiffType())
                && !SampleDiffTypeEnum.NORMAL.getType().equals(item.getDiffType());
    }

    private static BigDecimal averageTransferMinutes(List<LaunchTaskRecordDO> records) {
        Map<Long, List<LaunchTaskRecordDO>> byProcess = new HashMap<>();
        for (LaunchTaskRecordDO record : records) {
            if (record == null || record.getProcessId() == null || record.getCreateTime() == null) {
                continue;
            }
            byProcess.computeIfAbsent(record.getProcessId(), key -> new ArrayList<>()).add(record);
        }
        long totalMinutes = 0L;
        long pairs = 0L;
        Comparator<LaunchTaskRecordDO> order = Comparator
                .comparing(LaunchTaskRecordDO::getCreateTime)
                .thenComparing(LaunchTaskRecordDO::getId, Comparator.nullsLast(Long::compareTo));
        for (List<LaunchTaskRecordDO> list : byProcess.values()) {
            list.sort(order);
            for (int i = 1; i < list.size(); i++) {
                long gap = Duration.between(list.get(i - 1).getCreateTime(), list.get(i).getCreateTime())
                        .toMinutes();
                totalMinutes += Math.max(0L, gap);
                pairs++;
            }
        }
        if (pairs == 0) {
            return BigDecimal.ZERO.setScale(1, RoundingMode.HALF_UP);
        }
        return BigDecimal.valueOf(totalMinutes).divide(BigDecimal.valueOf(pairs), 1, RoundingMode.HALF_UP);
    }

    private static boolean matchesStyle(LaunchStyleDO style, String styleNo, String color) {
        if (style == null) {
            return false;
        }
        if (StrUtil.isNotBlank(styleNo) && !StrUtil.containsIgnoreCase(style.getStyleNo(), styleNo)) {
            return false;
        }
        if (StrUtil.isNotBlank(color) && !StrUtil.containsIgnoreCase(style.getColor(), color)) {
            return false;
        }
        return true;
    }

    private static LaunchEfficiencyReportRespDTO emptyReport(LocalDate reportDate) {
        LaunchEfficiencyReportRespDTO resp = new LaunchEfficiencyReportRespDTO();
        resp.setReportDate(reportDate);
        resp.setStartedProcessCount(0L);
        resp.setCompletedProcessCount(0L);
        resp.setStyleCount(0L);
        resp.setTaskRecordCount(0L);
        resp.setOperatorCount(0L);
        resp.setAvgTransferMinutes(BigDecimal.ZERO.setScale(1, RoundingMode.HALF_UP));
        resp.setOverdueNodeCount(0L);
        resp.setOverdueNodes(List.of());
        resp.setAiTaskCount(0L);
        resp.setAiSuccessCount(0L);
        resp.setAiFailedCount(0L);
        resp.setAiOutcomeUnknownCount(0L);
        resp.setAiCanceledCount(0L);
        resp.setAiRunningCount(0L);
        resp.setAiSuccessRate(BigDecimal.ZERO.setScale(1, RoundingMode.HALF_UP));
        resp.setAiCallCount(0L);
        resp.setAiCallSuccessCount(0L);
        resp.setAiCallFailedCount(0L);
        resp.setAiCallOutcomeUnknownCount(0L);
        resp.setAiCallStartedCount(0L);
        resp.setSampleBorrowCount(0L);
        resp.setSampleReturnCount(0L);
        resp.setSampleReturnBoardCount(0L);
        resp.setSampleOverdueCount(0L);
        resp.setInventoryCompletedCount(0L);
        resp.setInventoryDiffCount(0L);
        return resp;
    }

}
