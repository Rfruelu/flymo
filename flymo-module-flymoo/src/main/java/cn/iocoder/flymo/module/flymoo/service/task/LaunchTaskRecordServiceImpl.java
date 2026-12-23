package cn.iocoder.flymo.module.flymoo.service.task;

import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.CompleteTaskReqDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.task.LaunchTaskRecordDO;
import cn.iocoder.flymo.module.flymoo.dal.mysql.task.LaunchTaskRecordMapper;
import jakarta.annotation.Resource;
import org.flowable.task.api.Task;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

/**
 * 上新任务操作记录 Service 实现类
 */
@Service
@Validated
public class LaunchTaskRecordServiceImpl implements LaunchTaskRecordService {

    @Resource
    private LaunchTaskRecordMapper recordMapper;

    @Override
    public void saveRecord(Long userId, Long processId, Task task, CompleteTaskReqDTO req) {
        LaunchTaskRecordDO record = LaunchTaskRecordDO.builder()
                .taskId(task.getId())
                .processId(processId)
                .nodeCode(task.getFormKey())
                .operatorId(userId)
                .decision(req.getDecision())
                .comment(req.getComment() != null ? req.getComment() : "")
                .formData(req.getFormData())
                .build();
        recordMapper.insert(record);
    }

}