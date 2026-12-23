package cn.iocoder.flymo.module.flymoo.service.process;

import cn.iocoder.flymo.module.flymoo.controller.admin.process.vo.TriggerManualBranchReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.process.vo.TriggerReshootReqDTO;
import jakarta.validation.Valid;

/**
 * 上新流程消息触发 Service 接口（详设 §5.7：手动支线 / 静物图补拍 / 终止）
 */
public interface LaunchMessageService {

    /**
     * 触发手动页面支线：校验允许节点 + 支线未启动，写支线配置全局变量后发事件子流程消息（非中断）
     */
    void startManualPageBranch(Long userId, @Valid TriggerManualBranchReqDTO req);

    /**
     * 触发静物图补拍：取消当前 AI 图片生成任务后发边界消息，中断生成并进入补拍节点
     */
    void requestStillPhotoReshoot(Long userId, @Valid TriggerReshootReqDTO req);

    /**
     * 终止流程：写终止三要素 + status=TERMINATED 后删实例（缺陷 B3 等价语义）；已 TERMINATED 幂等返回
     */
    void terminate(Long userId, Long processId, String reason);

}