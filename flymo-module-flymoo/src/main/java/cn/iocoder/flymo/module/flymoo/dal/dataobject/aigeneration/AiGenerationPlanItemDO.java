package cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration;

import cn.iocoder.flymo.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenParamsDTO;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

/**
 * AI 生成计划项 DO：每个计划项审批后对应一个独立任务。
 */
@TableName(value = "flymoo_ai_generation_plan_item", autoResultMap = true)
@Data
@EqualsAndHashCode(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiGenerationPlanItemDO extends TenantBaseDO {

    @TableId
    private Long id;

    private Long planId;

    private Integer itemIndex;

    private String label;

    private Long styleId;

    private Integer genType;

    private Long modelId;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private AiGenParamsDTO params;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<Long> refMaterialIds;

    private Long promptId;

    private String promptTemplateCode;

    private Integer promptVersion;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private Map<String, String> promptVariables;

    private String promptNegativePrompt;

    private String prompt;

    private String promptSnapshot;

    private String requestFingerprint;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private Map<String, String> matrixValues;

    private Long taskId;

}
