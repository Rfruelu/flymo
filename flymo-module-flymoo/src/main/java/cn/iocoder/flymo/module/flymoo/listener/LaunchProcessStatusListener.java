package cn.iocoder.flymo.module.flymoo.listener;

import cn.iocoder.flymo.module.bpm.api.event.BpmProcessInstanceStatusEvent;
import cn.iocoder.flymo.module.bpm.api.event.BpmProcessInstanceStatusEventListener;
import cn.iocoder.flymo.module.bpm.enums.task.BpmProcessInstanceStatusEnum;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.process.LaunchProcessDO;
import cn.iocoder.flymo.module.flymoo.dal.mysql.process.LaunchProcessMapper;
import cn.iocoder.flymo.module.flymoo.enums.LaunchProcessStatusEnum;
import cn.iocoder.flymo.module.flymoo.enums.NodeCodeConstants;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 上新流程结束监听器：流程到达终态（通过/拒绝/取消）→ 业务主表 status=COMPLETED
 */
@Component
@Slf4j
public class LaunchProcessStatusListener extends BpmProcessInstanceStatusEventListener {

    @Resource
    private LaunchProcessMapper processMapper;

    @Override
    protected String getProcessDefinitionKey() {
        return NodeCodeConstants.PROCESS_DEFINITION_KEY;
    }

    @Override
    protected void onEvent(BpmProcessInstanceStatusEvent event) {
        if (!BpmProcessInstanceStatusEnum.isProcessEndStatus(event.getStatus())) {
            return;
        }
        LaunchProcessDO process = processMapper.selectByProcessInstanceId(event.getId());
        if (process == null) {
            log.warn("[onEvent][流程实例({}) 未找到上新流程业务记录]", event.getId());
            return;
        }
        // 删实例会同步派发 PROCESS_CANCELLED，若不改写会把 015 终止写入的 TERMINATED 覆盖成 COMPLETED
        if (LaunchProcessStatusEnum.TERMINATED.getStatus().equals(process.getStatus())) {
            return;
        }
        LaunchProcessDO update = new LaunchProcessDO();
        update.setId(process.getId());
        update.setStatus(LaunchProcessStatusEnum.COMPLETED.getStatus());
        processMapper.updateById(update);
    }

}