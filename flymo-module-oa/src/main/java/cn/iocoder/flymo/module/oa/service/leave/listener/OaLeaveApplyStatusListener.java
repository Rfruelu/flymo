package cn.iocoder.flymo.module.oa.service.leave.listener;

import cn.iocoder.flymo.module.bpm.api.event.BpmProcessInstanceStatusEvent;
import cn.iocoder.flymo.module.bpm.api.event.BpmProcessInstanceStatusEventListener;
import cn.iocoder.flymo.module.oa.enums.BpmModelConstants;
import cn.iocoder.flymo.module.oa.service.leave.OaLeaveApplyService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

/**
 * 请假申请审批结果监听器
 *
 * @author 芋道源码
 */
@Component
public class OaLeaveApplyStatusListener extends BpmProcessInstanceStatusEventListener {

    @Resource
    private OaLeaveApplyService leaveApplyService;

    @Override
    protected String getProcessDefinitionKey() {
        return BpmModelConstants.LEAVE_APPLY;
    }

    @Override
    protected void onEvent(BpmProcessInstanceStatusEvent event) {
        leaveApplyService.updateLeaveApplyStatus(Long.valueOf(event.getBusinessKey()), event.getStatus());
    }

}
