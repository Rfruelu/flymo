package cn.iocoder.flymo.module.flymoo.service.sample;

import cn.iocoder.flymo.framework.common.pojo.PageResult;
import cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo.SampleInventoryCompleteReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo.SampleInventoryCreateReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo.SampleInventoryPageReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo.SampleInventoryRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo.SampleInventoryScanReqDTO;

/**
 * 样衣盘点 Service 接口（工单 044）
 */
public interface SampleInventoryService {

    Long createInventory(Long operatorId, SampleInventoryCreateReqDTO req);

    PageResult<SampleInventoryRespDTO> getInventoryPage(SampleInventoryPageReqDTO req);

    SampleInventoryRespDTO getInventory(Long id);

    void scan(Long operatorId, SampleInventoryScanReqDTO req);

    void complete(Long operatorId, SampleInventoryCompleteReqDTO req);

}
