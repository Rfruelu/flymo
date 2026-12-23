package cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration;

import cn.iocoder.flymo.framework.tenant.core.db.TenantBaseDO;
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

/**
 * AI 生成付费调用账本 DO：每次可能产生费用的 Provider 调用一条，快照脱敏持久化。
 */
@TableName(value = "flymoo_ai_generation_call", autoResultMap = true)
@Data
@EqualsAndHashCode(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiGenerationCallDO extends TenantBaseDO {

    public static final String TYPE_IMAGE_GENERATION = "IMAGE_GENERATION";
    public static final String TYPE_VIDEO_SUBMIT = "VIDEO_SUBMIT";
    public static final String TYPE_IMAGE_EDIT = "IMAGE_EDIT";
    public static final String TYPE_UPSCALE = "UPSCALE";
    public static final String TYPE_PROMPT_ASSIST = "PROMPT_ASSIST";

    public static final String STATUS_STARTED = "STARTED";
    public static final String STATUS_SUCCEEDED = "SUCCEEDED";
    public static final String STATUS_FAILED = "FAILED";
    public static final String STATUS_OUTCOME_UNKNOWN = "OUTCOME_UNKNOWN";

    @TableId
    private Long id;

    private Long taskId;

    private Long planId;

    private Long planItemId;

    private Integer attemptNo;

    private String callType;

    private Integer itemIndex;

    private String idempotencyKey;

    private String requestFingerprint;

    private String status;

    private String externalTaskId;

    private String providerPlatform;

    private String providerModel;

    private String sourceUrl;

    private String requestSnapshot;

    private String responseSnapshot;

    private String outputSnapshot;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<String> resultUrls;

    private String errorMsg;

}
