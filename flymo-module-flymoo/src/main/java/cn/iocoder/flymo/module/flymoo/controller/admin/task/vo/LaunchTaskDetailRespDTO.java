package cn.iocoder.flymo.module.flymoo.controller.admin.task.vo;

import cn.iocoder.flymo.module.flymoo.controller.admin.style.vo.StyleRespDTO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;
import java.util.Map;

@Schema(description = "管理后台 - 上新任务详情 Response DTO")
@Data
public class LaunchTaskDetailRespDTO {

    @Schema(description = "任务 ID")
    private String taskId;

    @Schema(description = "业务主表 id")
    private Long processId;

    @Schema(description = "节点编码")
    private String nodeCode;

    @Schema(description = "formcreate 表单 ID")
    private Long formId;

    @Schema(description = "已保存表单数据")
    private Map<String, Object> formData;

    @Schema(description = "已保存组件输出快照（回显）")
    private List<NodeOutputItemDTO> outputs;

    @Schema(description = "款式列表")
    private List<StyleRespDTO> styles;

    @Schema(description = "上新冻结标志")
    private Boolean frozen;

    @Schema(description = "冻结时等待动作")
    private String waitingAction;

    @Schema(description = "冻结时应跳转的视频任务 ID")
    private String waitingActionTaskId;

    @Schema(description = "冻结时应跳转的视频节点编码")
    private String waitingActionNodeCode;

    @Schema(description = "当前节点合法决定值")
    private List<String> allowedDecisions;

    @Schema(description = "分支类型")
    private String branchType;

    @Schema(description = "会签读模型（仅会签/多实例审核节点返回）")
    private CountersignInfoDTO countersign;

    @Schema(description = "平台上新审核读模型（仅上新节点返回）")
    private List<PlatformReviewItemDTO> platforms;

    @Schema(description = "页面整改模式（流程变量 pageReworkMode）")
    private Boolean pageReworkMode;

    @Schema(description = "页面整改路线（流程变量 pageReworkRoute）")
    private String pageReworkRoute;

}