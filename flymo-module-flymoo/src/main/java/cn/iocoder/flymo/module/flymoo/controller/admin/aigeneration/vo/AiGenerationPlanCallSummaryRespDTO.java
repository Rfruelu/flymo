package cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;
import java.util.Map;

@Schema(description = "管理后台 - AI 生成计划账本汇总 Response DTO")
@Data
public class AiGenerationPlanCallSummaryRespDTO {

    private Long planId;

    private Integer totalCalls;

    private Integer startedCalls;

    private Integer succeededCalls;

    private Integer failedCalls;

    private Integer outcomeUnknownCalls;

    private List<ItemSummary> items;

    @Data
    public static class ItemSummary {

        private Long planItemId;

        private Integer itemIndex;

        private String label;

        private Map<String, String> matrixValues;

        private Long taskId;

        private Integer taskStatus;

        private Integer totalCalls;

        private Integer startedCalls;

        private Integer succeededCalls;

        private Integer failedCalls;

        private Integer outcomeUnknownCalls;

        private List<AiGenerationCallRespDTO> calls;
    }

}
