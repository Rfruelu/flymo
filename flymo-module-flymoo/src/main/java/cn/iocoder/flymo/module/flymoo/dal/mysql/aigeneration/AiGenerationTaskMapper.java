package cn.iocoder.flymo.module.flymoo.dal.mysql.aigeneration;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.flymo.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.flymo.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationTaskDO;
import cn.iocoder.flymo.module.flymoo.enums.AiGenTypeEnum;
import cn.iocoder.flymo.module.flymoo.enums.AiGenerationStatusEnum;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

/**
 * AI 生成任务 Mapper
 *
 * <p>所有状态流转都是条件 UPDATE（{@code WHERE id=? AND status=?}），返回是否命中，
 * 供上层做并发守卫（详设 §7.5 / §7.7）。{@code update_time} 显式赋值：
 * H2 无 {@code ON UPDATE CURRENT_TIMESTAMP}，超时扫描依赖该列，必须跨库一致。</p>
 */
@Mapper
public interface AiGenerationTaskMapper extends BaseMapperX<AiGenerationTaskDO> {

    int ERROR_MSG_MAX_LENGTH = 1024;

    default AiGenerationTaskDO selectByRequestId(String requestId) {
        return selectOne(AiGenerationTaskDO::getRequestId, requestId);
    }

    /**
     * 同指纹可复用的进行中/已成功/结果未知任务（最新在前）
     */
    default List<AiGenerationTaskDO> selectListByFingerprint(String fingerprint) {
        return selectList(new LambdaQueryWrapperX<AiGenerationTaskDO>()
                .eq(AiGenerationTaskDO::getRequestFingerprint, fingerprint)
                .in(AiGenerationTaskDO::getStatus, AiGenerationStatusEnum.PENDING.getStatus(),
                        AiGenerationStatusEnum.RUNNING.getStatus(),
                        AiGenerationStatusEnum.SUCCEEDED.getStatus(),
                        AiGenerationStatusEnum.OUTCOME_UNKNOWN.getStatus())
                .orderByDesc(AiGenerationTaskDO::getId)
                // 当前读：锁内重查必须看到前一事务刚提交的同指纹任务，避免 RR 快照漏读导致重复建任务
                .last("FOR UPDATE"));
    }

    default List<AiGenerationTaskDO> selectListByPlanId(Long planId) {
        return selectList(new LambdaQueryWrapperX<AiGenerationTaskDO>()
                .eq(AiGenerationTaskDO::getPlanId, planId)
                .orderByAsc(AiGenerationTaskDO::getId));
    }

    default List<AiGenerationTaskDO> selectListByProcessIds(Collection<Long> processIds) {
        if (processIds == null || processIds.isEmpty()) {
            return List.of();
        }
        return selectList(new LambdaQueryWrapperX<AiGenerationTaskDO>()
                .in(AiGenerationTaskDO::getProcessId, processIds)
                .orderByDesc(AiGenerationTaskDO::getId));
    }

    default List<AiGenerationTaskDO> selectListByProcessAndNode(Long processId, String nodeCode) {
        return selectList(new LambdaQueryWrapperX<AiGenerationTaskDO>()
                .eq(AiGenerationTaskDO::getProcessId, processId)
                .eq(AiGenerationTaskDO::getNodeCode, nodeCode)
                .orderByDesc(AiGenerationTaskDO::getId));
    }

    /**
     * 状态抢占：命中返回 true，唯一成功者继续执行
     */
    default boolean casStatus(Long id, Integer fromStatus, Integer toStatus) {
        return update(new LambdaUpdateWrapper<AiGenerationTaskDO>()
                .eq(AiGenerationTaskDO::getId, id)
                .eq(AiGenerationTaskDO::getStatus, fromStatus)
                .set(AiGenerationTaskDO::getStatus, toStatus)
                .set(AiGenerationTaskDO::getUpdateTime, LocalDateTime.now())) > 0;
    }

    /**
     * 线程池拒绝 → 回退 PENDING 交恢复扫描重投；仅 RUNNING 可回退，避免复活已取消任务
     */
    default boolean revertToPending(Long id, LocalDateTime nextPollTime) {
        return update(new LambdaUpdateWrapper<AiGenerationTaskDO>()
                .eq(AiGenerationTaskDO::getId, id)
                .eq(AiGenerationTaskDO::getStatus, AiGenerationStatusEnum.RUNNING.getStatus())
                .set(AiGenerationTaskDO::getStatus, AiGenerationStatusEnum.PENDING.getStatus())
                .set(AiGenerationTaskDO::getNextPollTime, nextPollTime)
                .set(AiGenerationTaskDO::getUpdateTime, LocalDateTime.now())) > 0;
    }

    /**
     * 成功落库：result_material_ids 为 JSON 列，必须走实体更新以套用 JacksonTypeHandler
     */
    default boolean updateSucceeded(Long id, List<Long> resultMaterialIds) {
        AiGenerationTaskDO update = new AiGenerationTaskDO();
        update.setStatus(AiGenerationStatusEnum.SUCCEEDED.getStatus());
        update.setResultMaterialIds(resultMaterialIds);
        update.setUpdateTime(LocalDateTime.now());
        return update(update, new LambdaUpdateWrapper<AiGenerationTaskDO>()
                .eq(AiGenerationTaskDO::getId, id)
                .eq(AiGenerationTaskDO::getStatus, AiGenerationStatusEnum.RUNNING.getStatus())) > 0;
    }

    /**
     * 置失败：仅 RUNNING，已取消/已成功的迟到异常不覆盖终态
     */
    default boolean markFailed(Long id, String errorMsg) {
        return update(new LambdaUpdateWrapper<AiGenerationTaskDO>()
                .eq(AiGenerationTaskDO::getId, id)
                .eq(AiGenerationTaskDO::getStatus, AiGenerationStatusEnum.RUNNING.getStatus())
                .set(AiGenerationTaskDO::getStatus, AiGenerationStatusEnum.FAILED.getStatus())
                .set(AiGenerationTaskDO::getErrorMsg, truncateErrorMsg(errorMsg))
                .set(AiGenerationTaskDO::getUpdateTime, LocalDateTime.now())) > 0;
    }

    /**
     * 结果未知：仅 RUNNING，迟到异常/超时不得静默转为可自动重试的 FAILED
     */
    default boolean markOutcomeUnknown(Long id, String errorMsg) {
        return update(new LambdaUpdateWrapper<AiGenerationTaskDO>()
                .eq(AiGenerationTaskDO::getId, id)
                .in(AiGenerationTaskDO::getStatus, AiGenerationStatusEnum.RUNNING.getStatus(),
                        AiGenerationStatusEnum.PENDING.getStatus())
                .set(AiGenerationTaskDO::getStatus, AiGenerationStatusEnum.OUTCOME_UNKNOWN.getStatus())
                .set(AiGenerationTaskDO::getErrorMsg, truncateErrorMsg(errorMsg))
                .set(AiGenerationTaskDO::getUpdateTime, LocalDateTime.now())) > 0;
    }

    /**
     * 结果未知人工确认重试：OUTCOME_UNKNOWN→PENDING，落确认人/时间/原因审计
     */
    default boolean retryUnknownToPending(Long id, Long modelId, Long confirmedBy, String reason) {
        return update(new LambdaUpdateWrapper<AiGenerationTaskDO>()
                .eq(AiGenerationTaskDO::getId, id)
                .eq(AiGenerationTaskDO::getStatus, AiGenerationStatusEnum.OUTCOME_UNKNOWN.getStatus())
                .set(AiGenerationTaskDO::getStatus, AiGenerationStatusEnum.PENDING.getStatus())
                .set(AiGenerationTaskDO::getNextPollTime, LocalDateTime.now())
                .set(AiGenerationTaskDO::getErrorMsg, "")
                .set(AiGenerationTaskDO::getRetryConfirmedBy, confirmedBy)
                .set(AiGenerationTaskDO::getRetryConfirmedAt, LocalDateTime.now())
                .set(AiGenerationTaskDO::getRetryConfirmReason, truncateRetryReason(reason))
                .set(AiGenerationTaskDO::getUpdateTime, LocalDateTime.now())
                .set(modelId != null, AiGenerationTaskDO::getModelId, modelId)
                .setSql("retry_count = retry_count + 1")) > 0;
    }

    /**
     * 重试：FAILED→PENDING，可换模型；清空失败原因并累加 retry_count
     */
    default boolean retryToPending(Long id, Long modelId) {
        return update(new LambdaUpdateWrapper<AiGenerationTaskDO>()
                .eq(AiGenerationTaskDO::getId, id)
                .eq(AiGenerationTaskDO::getStatus, AiGenerationStatusEnum.FAILED.getStatus())
                .set(AiGenerationTaskDO::getStatus, AiGenerationStatusEnum.PENDING.getStatus())
                .set(AiGenerationTaskDO::getNextPollTime, LocalDateTime.now())
                .set(AiGenerationTaskDO::getErrorMsg, "")
                .set(AiGenerationTaskDO::getUpdateTime, LocalDateTime.now())
                .set(modelId != null, AiGenerationTaskDO::getModelId, modelId)
                .setSql("retry_count = retry_count + 1")) > 0;
    }

    /**
     * 取消：仅 PENDING/RUNNING；终态不可逆
     */
    default boolean cancel(Long id) {
        return update(new LambdaUpdateWrapper<AiGenerationTaskDO>()
                .eq(AiGenerationTaskDO::getId, id)
                .in(AiGenerationTaskDO::getStatus, AiGenerationStatusEnum.PENDING.getStatus(),
                        AiGenerationStatusEnum.RUNNING.getStatus())
                .set(AiGenerationTaskDO::getStatus, AiGenerationStatusEnum.CANCELED.getStatus())
                .set(AiGenerationTaskDO::getUpdateTime, LocalDateTime.now())) > 0;
    }

    /**
     * 按流程 + 节点批量取消：仅 PENDING/RUNNING；终态不可逆，返回命中条数（015 补拍中断当前生成）
     */
    default int cancelByProcessAndNode(Long processId, String nodeCode) {
        return update(new LambdaUpdateWrapper<AiGenerationTaskDO>()
                .eq(AiGenerationTaskDO::getProcessId, processId)
                .eq(AiGenerationTaskDO::getNodeCode, nodeCode)
                .in(AiGenerationTaskDO::getStatus, AiGenerationStatusEnum.PENDING.getStatus(),
                        AiGenerationStatusEnum.RUNNING.getStatus())
                .set(AiGenerationTaskDO::getStatus, AiGenerationStatusEnum.CANCELED.getStatus())
                .set(AiGenerationTaskDO::getUpdateTime, LocalDateTime.now()));
    }

    /**
     * 恢复扫描：图片 PENDING 且 next_poll_time 到期（节点宕机 / 线程池拒绝回退），走 idx_status_poll
     */
    default List<AiGenerationTaskDO> selectDueImagePending(LocalDateTime now, int limit) {
        return selectList(new LambdaQueryWrapperX<AiGenerationTaskDO>()
                .eq(AiGenerationTaskDO::getGenType, AiGenTypeEnum.IMAGE.getType())
                .eq(AiGenerationTaskDO::getStatus, AiGenerationStatusEnum.PENDING.getStatus())
                .le(AiGenerationTaskDO::getNextPollTime, now)
                .orderByAsc(AiGenerationTaskDO::getNextPollTime)
                .orderByAsc(AiGenerationTaskDO::getId)
                .last("LIMIT " + limit));
    }

    /**
     * 超时收敛：图片 RUNNING 且 update_time 早于 deadline；无法确认付费调用结果，转 OUTCOME_UNKNOWN
     */
    default int failTimeoutImage(LocalDateTime deadline, String errorMsg) {
        return update(new LambdaUpdateWrapper<AiGenerationTaskDO>()
                .eq(AiGenerationTaskDO::getGenType, AiGenTypeEnum.IMAGE.getType())
                .eq(AiGenerationTaskDO::getStatus, AiGenerationStatusEnum.RUNNING.getStatus())
                .lt(AiGenerationTaskDO::getUpdateTime, deadline)
                .set(AiGenerationTaskDO::getStatus, AiGenerationStatusEnum.OUTCOME_UNKNOWN.getStatus())
                .set(AiGenerationTaskDO::getErrorMsg, truncateErrorMsg(errorMsg))
                .set(AiGenerationTaskDO::getUpdateTime, LocalDateTime.now()));
    }

    static String truncateErrorMsg(String errorMsg) {
        // 不用 StrUtil.maxLength：它会追加 "..." 导致超出 varchar(1024)
        return StrUtil.sub(StrUtil.nullToEmpty(errorMsg), 0, ERROR_MSG_MAX_LENGTH);
    }

    static String truncateRetryReason(String reason) {
        return StrUtil.sub(StrUtil.nullToEmpty(reason), 0, 512);
    }

    /**
     * 视频轮询扫描：gen_type=2 且 RUNNING 且 next_poll_time 到期，走 idx_status_poll（详设 §7.2）
     */
    default List<AiGenerationTaskDO> selectDueVideoRunning(LocalDateTime now, int limit) {
        return selectList(new LambdaQueryWrapperX<AiGenerationTaskDO>()
                .eq(AiGenerationTaskDO::getGenType, AiGenTypeEnum.VIDEO.getType())
                .eq(AiGenerationTaskDO::getStatus, AiGenerationStatusEnum.RUNNING.getStatus())
                .le(AiGenerationTaskDO::getNextPollTime, now)
                .orderByAsc(AiGenerationTaskDO::getNextPollTime)
                .orderByAsc(AiGenerationTaskDO::getId)
                .last("LIMIT " + limit));
    }

    /**
     * 视频总超时收敛：gen_type=2 且 RUNNING 且 create_time 早于 deadline；结果未知。
     * 不能用 update_time：每次轮询退避都会刷新 update_time，会导致总超时永远不触发。
     */
    default int failTimeoutVideo(LocalDateTime deadline, String errorMsg) {
        return update(new LambdaUpdateWrapper<AiGenerationTaskDO>()
                .eq(AiGenerationTaskDO::getGenType, AiGenTypeEnum.VIDEO.getType())
                .eq(AiGenerationTaskDO::getStatus, AiGenerationStatusEnum.RUNNING.getStatus())
                .lt(AiGenerationTaskDO::getCreateTime, deadline)
                .set(AiGenerationTaskDO::getStatus, AiGenerationStatusEnum.OUTCOME_UNKNOWN.getStatus())
                .set(AiGenerationTaskDO::getErrorMsg, truncateErrorMsg(errorMsg))
                .set(AiGenerationTaskDO::getUpdateTime, LocalDateTime.now()));
    }

    /**
     * 视频提交成功落库：dispatch 已 CAS PENDING→RUNNING，此处仅在 RUNNING 上写 external_task_id + next_poll_time，
     * 保持 RUNNING（详设 §5.8）。条件 UPDATE 防并发覆盖已取消/已终态任务。
     */
    default boolean updateSubmitted(Long id, String externalTaskId, LocalDateTime nextPollTime) {
        return update(new LambdaUpdateWrapper<AiGenerationTaskDO>()
                .eq(AiGenerationTaskDO::getId, id)
                .eq(AiGenerationTaskDO::getStatus, AiGenerationStatusEnum.RUNNING.getStatus())
                .set(AiGenerationTaskDO::getExternalTaskId, externalTaskId)
                .set(AiGenerationTaskDO::getNextPollTime, nextPollTime)
                .set(AiGenerationTaskDO::getUpdateTime, LocalDateTime.now())) > 0;
    }

    /**
     * 视频退避：仅 RUNNING 更新 next_poll_time（查询 RUNNING / 查询异常均不改终态，详设 §7.2 / §7.3）
     */
    default boolean scheduleNextPoll(Long id, LocalDateTime nextPollTime) {
        return update(new LambdaUpdateWrapper<AiGenerationTaskDO>()
                .eq(AiGenerationTaskDO::getId, id)
                .eq(AiGenerationTaskDO::getStatus, AiGenerationStatusEnum.RUNNING.getStatus())
                .set(AiGenerationTaskDO::getNextPollTime, nextPollTime)
                .set(AiGenerationTaskDO::getUpdateTime, LocalDateTime.now())) > 0;
    }

}