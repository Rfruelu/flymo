package cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 样衣流转 Request DTO（借出/拍摄/归还/归位/退板）")
@Data
public class SampleTransitionReqDTO {

    @Schema(description = "样衣编码（编码输入，不接扫码硬件）", requiredMode = Schema.RequiredMode.REQUIRED, example = "SY-001")
    @NotBlank(message = "样衣编码不能为空")
    private String sampleCode;

    @Schema(description = "动作：BORROW 借出 / SHOOT 拍摄 / RETURN 归还 / SHELVE 归位 / RETURN_BOARD 退板",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "BORROW")
    @NotBlank(message = "流转动作不能为空")
    private String action;

    @Schema(description = "仓位编码（按动作要求填写，空则保留当前仓位）", example = "A-01")
    private String locationCode;

    @Schema(description = "借用人（借出必填）", example = "张三")
    @Size(max = 64, message = "借用人长度不能超过 64")
    private String borrower;

    @Schema(description = "预计归还时间（借出必填）")
    private LocalDateTime borrowDueTime;

    @Schema(description = "备注（退板必填，作为退板原因）")
    @Size(max = 512, message = "备注长度不能超过 512")
    private String remark;

}
