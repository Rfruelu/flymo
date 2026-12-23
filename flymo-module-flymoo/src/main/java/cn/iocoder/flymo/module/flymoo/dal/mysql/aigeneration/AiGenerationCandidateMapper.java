package cn.iocoder.flymo.module.flymoo.dal.mysql.aigeneration;

import cn.iocoder.flymo.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.flymo.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationCandidateDO;
import cn.iocoder.flymo.module.flymoo.enums.AiCandidateSelectStatusEnum;
import cn.iocoder.flymo.module.flymoo.enums.AiCandidateSourceEnum;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDateTime;
import java.util.List;

/**
 * AI 生成候选结果 Mapper（031）
 */
@Mapper
public interface AiGenerationCandidateMapper extends BaseMapperX<AiGenerationCandidateDO> {

    default List<AiGenerationCandidateDO> selectListByTaskId(Long taskId) {
        return selectList(new LambdaQueryWrapperX<AiGenerationCandidateDO>()
                .eq(AiGenerationCandidateDO::getTaskId, taskId)
                .orderByAsc(AiGenerationCandidateDO::getId));
    }

    default List<AiGenerationCandidateDO> selectListByProcessAndNode(Long processId, String nodeCode) {
        return selectList(new LambdaQueryWrapperX<AiGenerationCandidateDO>()
                .eq(AiGenerationCandidateDO::getProcessId, processId)
                .eq(AiGenerationCandidateDO::getNodeCode, nodeCode)
                .orderByAsc(AiGenerationCandidateDO::getId));
    }

    default AiGenerationCandidateDO selectByTaskAndSourceAndMaterial(Long taskId, Integer sourceType,
                                                                    Long materialId) {
        return selectOne(new LambdaQueryWrapperX<AiGenerationCandidateDO>()
                .eq(AiGenerationCandidateDO::getTaskId, taskId)
                .eq(AiGenerationCandidateDO::getSourceType, sourceType)
                .eq(AiGenerationCandidateDO::getMaterialId, materialId));
    }

    /**
     * 同一任务仅保留一个已选用结果：其他已选用候选回退为候选态并清空操作人/时间
     */
    default int clearSelected(Long taskId, Long excludeId) {
        return update(new LambdaUpdateWrapper<AiGenerationCandidateDO>()
                .eq(AiGenerationCandidateDO::getTaskId, taskId)
                .eq(AiGenerationCandidateDO::getSelectStatus, AiCandidateSelectStatusEnum.SELECTED.getStatus())
                .ne(AiGenerationCandidateDO::getId, excludeId)
                .set(AiGenerationCandidateDO::getSelectStatus, AiCandidateSelectStatusEnum.CANDIDATE.getStatus())
                .set(AiGenerationCandidateDO::getSelectedBy, null)
                .set(AiGenerationCandidateDO::getSelectedAt, null)
                .set(AiGenerationCandidateDO::getUpdateTime, LocalDateTime.now()));
    }

    default boolean markSelected(Long id, Long selectedBy, LocalDateTime selectedAt) {
        return update(new LambdaUpdateWrapper<AiGenerationCandidateDO>()
                .eq(AiGenerationCandidateDO::getId, id)
                .in(AiGenerationCandidateDO::getSelectStatus, AiCandidateSelectStatusEnum.CANDIDATE.getStatus(),
                        AiCandidateSelectStatusEnum.SELECTED.getStatus())
                .set(AiGenerationCandidateDO::getSelectStatus, AiCandidateSelectStatusEnum.SELECTED.getStatus())
                .set(AiGenerationCandidateDO::getSelectedBy, selectedBy)
                .set(AiGenerationCandidateDO::getSelectedAt, selectedAt)
                .set(AiGenerationCandidateDO::getUpdateTime, LocalDateTime.now())) > 0;
    }

    /**
     * 弃用候选：仅候选态可弃用（已弃用幂等由上层短路）
     */
    default boolean markDiscarded(Long id) {
        return update(new LambdaUpdateWrapper<AiGenerationCandidateDO>()
                .eq(AiGenerationCandidateDO::getId, id)
                .eq(AiGenerationCandidateDO::getSelectStatus, AiCandidateSelectStatusEnum.CANDIDATE.getStatus())
                .set(AiGenerationCandidateDO::getSelectStatus, AiCandidateSelectStatusEnum.DISCARDED.getStatus())
                .set(AiGenerationCandidateDO::getUpdateTime, LocalDateTime.now())) > 0;
    }

    default AiGenerationCandidateDO selectGeneratedByTask(Long taskId) {
        List<AiGenerationCandidateDO> list = selectList(new LambdaQueryWrapperX<AiGenerationCandidateDO>()
                .eq(AiGenerationCandidateDO::getTaskId, taskId)
                .eq(AiGenerationCandidateDO::getSourceType, AiCandidateSourceEnum.GENERATED.getSourceType())
                .orderByDesc(AiGenerationCandidateDO::getId));
        return list.isEmpty() ? null : list.get(0);
    }

}
