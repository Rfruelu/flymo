package cn.iocoder.flymo.module.flymoo.service.process;

import cn.iocoder.flymo.framework.common.pojo.PageResult;
import cn.iocoder.flymo.module.flymoo.controller.admin.process.vo.LaunchProcessCreateReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.process.vo.LaunchProcessPageReqVO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.process.LaunchProcessDO;
import jakarta.validation.Valid;

/**
 * 上新流程 Service 接口
 */
public interface LaunchProcessService {

    /**
     * 启动上新流程：businessKey 幂等，创建 Flowable 实例并写业务主表 RUNNING
     *
     * @param userId 发起人用户 ID
     * @param req    启动请求
     * @return 业务主表 id
     */
    Long create(Long userId, @Valid LaunchProcessCreateReqDTO req);

    /**
     * 上新流程分页
     */
    PageResult<LaunchProcessDO> getProcessPage(LaunchProcessPageReqVO pageReqVO);

    /**
     * 获得上新流程，不存在抛 {@link cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants#LAUNCH_PROCESS_NOT_EXISTS}
     */
    LaunchProcessDO getProcess(Long id);

    /**
     * 获得流程实例 ID（015 消息触发），流程不存在抛 LAUNCH_PROCESS_NOT_EXISTS
     */
    String getProcessInstanceId(Long processId);

    /**
     * 是否允许触发手动页面支线的主线节点（概设 §4.4：静物图修图审核通过后 ~ 文案输出至模特图修图审核之间）
     */
    boolean isManualBranchAllowedNode(String nodeCode);

    /**
     * 写终止三要素 + status=TERMINATED（015 终止流程）
     *
     * @param processId 业务主表 id
     * @param userId    终止人
     * @param reason    终止原因
     */
    void markTerminated(Long processId, Long userId, String reason);

}