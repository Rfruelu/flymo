package cn.iocoder.flymo.module.flymoo.service.task;

import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.CompleteTaskReqDTO;
import org.flowable.task.api.Task;

/**
 * 上新任务操作记录 Service 接口
 */
public interface LaunchTaskRecordService {

    /**
     * 保存任务操作记录（decision/comment/attachments）
     */
    void saveRecord(Long userId, Long processId, Task task, CompleteTaskReqDTO req);

}