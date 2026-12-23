package cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration;

import cn.iocoder.flymo.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.flymo.module.flymoo.enums.AiCandidateSelectStatusEnum;
import cn.iocoder.flymo.module.flymoo.enums.AiCandidateSourceEnum;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * AI 生成候选结果 DO（031）
 *
 * <p>同一任务可保留多条候选（原始/生成/精修），最终仅一条 SELECTED 回写节点输出。</p>
 */
@TableName("flymoo_ai_generation_candidate")
@Data
@EqualsAndHashCode(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiGenerationCandidateDO extends TenantBaseDO {

    @TableId
    private Long id;

    /**
     * AI 生成任务 ID
     */
    private Long taskId;

    /**
     * 上新流程业务主表 ID
     */
    private Long processId;

    /**
     * 触发节点编码
     */
    private String nodeCode;

    /**
     * 款式 ID；0 = 流程级
     */
    private Long styleId;

    /**
     * 生成类型（{@link cn.iocoder.flymo.module.flymoo.enums.AiGenTypeEnum}）
     */
    private Integer genType;

    /**
     * 所属生成计划 ID（非计划任务为空）
     */
    private Long planId;

    /**
     * 所属生成计划项 ID（非计划任务为空）
     */
    private Long planItemId;

    /**
     * 来源类型：1 原始 / 2 生成 / 3 精修（{@link AiCandidateSourceEnum}）
     */
    private Integer sourceType;

    /**
     * 候选素材 ID（flymoo_material.id）
     */
    private Long materialId;

    /**
     * 候选文件 URL
     */
    private String fileUrl;

    /**
     * 候选名称
     */
    private String name;

    /**
     * 分辨率（视频恒为空串）
     */
    private String resolution;

    /**
     * 精修来源候选 ID（指向被精修替换的生成候选）
     */
    private Long parentCandidateId;

    /**
     * 选用状态：0 候选 / 1 已选用 / 2 已弃用（{@link AiCandidateSelectStatusEnum}）
     */
    private Integer selectStatus;

    /**
     * 选用操作人
     */
    private Long selectedBy;

    /**
     * 选用时间
     */
    private LocalDateTime selectedAt;

}
