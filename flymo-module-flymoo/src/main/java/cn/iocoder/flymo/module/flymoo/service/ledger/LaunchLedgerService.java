package cn.iocoder.flymo.module.flymoo.service.ledger;

import cn.iocoder.flymo.framework.common.pojo.PageResult;
import cn.iocoder.flymo.module.flymoo.controller.admin.ledger.vo.LaunchLedgerPageReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.ledger.vo.LaunchLedgerRespDTO;

/**
 * 款号全链路进度台账：只读聚合流程/款式/任务/计划/AI 任务，不写任何业务表
 */
public interface LaunchLedgerService {

    PageResult<LaunchLedgerRespDTO> getLedgerPage(LaunchLedgerPageReqDTO req);

}
