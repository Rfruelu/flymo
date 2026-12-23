package cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - AI 生成付费调用账本 Response DTO")
@Data
public class AiGenerationCallRespDTO {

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

    private List<String> resultUrls;

    private String errorMsg;

    private LocalDateTime createTime;

}
