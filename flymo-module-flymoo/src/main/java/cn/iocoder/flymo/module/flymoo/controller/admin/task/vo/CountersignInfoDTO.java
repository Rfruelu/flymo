package cn.iocoder.flymo.module.flymoo.controller.admin.task.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 会签任务读模型（审核人 / 历史意见 / 本轮进度）")
@Data
public class CountersignInfoDTO {

    @Schema(description = "会签模式：SEQUENTIAL 顺序 / PARALLEL 并行")
    private String mode;

    @Schema(description = "全部审核人用户 ID（顺序会签按审批顺序）")
    private List<Long> reviewerIds;

    @Schema(description = "本轮审核人总数")
    private Integer total;

    @Schema(description = "本轮已提交人数")
    private Integer completed;

    @Schema(description = "本轮聚合结果（末人提交后写入，未写入为 null）")
    private Boolean allApproved;

    @Schema(description = "本轮历史意见")
    private List<Record> records;

    @Schema(description = "会签审核意见")
    @Data
    public static class Record {

        @Schema(description = "操作人用户 ID")
        private Long operatorId;

        @Schema(description = "决定值")
        private String decision;

        @Schema(description = "审核意见")
        private String comment;

        @Schema(description = "提交时间")
        private LocalDateTime createTime;

    }

}