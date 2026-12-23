package cn.iocoder.flymo.module.flymoo.service.style;

import cn.iocoder.flymo.module.flymoo.controller.admin.style.vo.StyleConfirmReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.style.vo.StyleRespDTO;

import java.util.List;

/**
 * 上新款式 Service 接口
 */
public interface LaunchStyleService {

    /**
     * 获得流程的款式列表
     *
     * @param processId 业务主表 id
     * @return 款式列表
     */
    List<StyleRespDTO> listByProcessId(Long processId);

    /**
     * 在静物拍摄任务中确认款式，保留未变化款式的 ID，逻辑删除本次未提交的款式。
     */
    List<StyleRespDTO> confirm(StyleConfirmReqDTO req);

}