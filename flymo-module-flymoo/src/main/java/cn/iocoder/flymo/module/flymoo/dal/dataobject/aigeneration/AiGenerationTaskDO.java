package cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration;

import cn.iocoder.flymo.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenParamsDTO;
import cn.iocoder.flymo.module.flymoo.enums.AiGenTypeEnum;
import cn.iocoder.flymo.module.flymoo.enums.AiGenerationStatusEnum;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * AI 生成任务 DO（详设 §3.11）
 *
 * <p>图片无外部任务：{@code externalTaskId} 恒为空，{@code nextPollTime} 仅作恢复扫描依据。</p>
 */
@TableName(value = "flymoo_ai_generation_task", autoResultMap = true)
@Data
@EqualsAndHashCode(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiGenerationTaskDO extends TenantBaseDO {

    @TableId
    private Long id;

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
     * 生成类型
     *
     * 枚举 {@link AiGenTypeEnum}
     */
    private Integer genType;

    /**
     * 芋道 ai_model 模型 ID
     */
    private Long modelId;

    /**
     * 生成参数（尺寸/比例/数量/时长/音频）
     */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private AiGenParamsDTO params;

    /**
     * 参考素材 ID 列表
     */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<Long> refMaterialIds;

    /**
     * 选用的提示词版本行 ID；0 = 手填
     */
    private Long promptId;

    /**
     * 提示词模板编码快照
     */
    private String promptTemplateCode;

    /**
     * 提示词模板版本快照；0 = 手填
     */
    private Integer promptVersion;

    /**
     * 提示词变量值快照
     */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private Map<String, String> promptVariables;

    /**
     * 提示词负面词快照
     */
    private String promptNegativePrompt;

    /**
     * 提示词快照（渲染后文本，提交时固化）
     */
    private String promptSnapshot;

    /**
     * 创建请求 ID（幂等键，uk_request_id）
     */
    private String requestId;

    /**
     * 视频服务商外部任务 ID（图片为空）
     */
    private String externalTaskId;

    /**
     * 状态
     *
     * 枚举 {@link AiGenerationStatusEnum}
     */
    private Integer status;

    /**
     * 结果素材 ID 列表
     */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<Long> resultMaterialIds;

    /**
     * 失败原因（入库前脱敏密钥）
     */
    private String errorMsg;

    /**
     * 提交重试次数
     */
    private Integer retryCount;

    /**
     * 下次调度时间（视频=下次轮询；图片=恢复扫描依据）
     */
    private LocalDateTime nextPollTime;

    /**
     * 规范请求指纹（同参防重复计费）
     */
    private String requestFingerprint;

    /**
     * 所属生成计划 ID（审批后才执行）
     */
    private Long planId;

    /**
     * 所属生成计划项 ID
     */
    private Long planItemId;

    /**
     * 结果未知人工重试确认人
     */
    private Long retryConfirmedBy;

    /**
     * 结果未知人工重试确认时间
     */
    private LocalDateTime retryConfirmedAt;

    /**
     * 结果未知人工重试确认原因
     */
    private String retryConfirmReason;

}