package cn.iocoder.flymo.module.flymoo.service.prompt;

import cn.iocoder.flymo.framework.common.pojo.PageResult;
import cn.iocoder.flymo.module.flymoo.controller.admin.prompt.vo.PromptPageReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.prompt.vo.PromptSaveReqDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.prompt.PromptDO;
import jakarta.validation.Valid;

import java.util.List;

/**
 * 提示词模板 Service 接口（每行 = 不可变版本）
 */
public interface PromptService {

    /**
     * 保存提示词模板：id 空=新增（version=1），非空=按原 templateCode 生成新版本；
     * 旧版本行保持不可变；status 缺省 0（启用）
     *
     * @param req 保存请求
     * @return 新版本行 id
     */
    Long savePrompt(@Valid PromptSaveReqDTO req);

    /**
     * 提示词版本启停（幂等）：0 启用 1 停用
     *
     * @param id     提示词版本行 id
     * @param status 状态
     */
    void updatePromptStatus(Long id, Integer status);

    /**
     * 删除提示词版本（逻辑删除）
     *
     * @param id 提示词版本行 id
     */
    void deletePrompt(Long id);

    /**
     * 获得提示词版本（AI 生成任务提交时固化快照用）
     *
     * @param id 提示词版本行 id
     * @return 提示词版本
     */
    PromptDO getPrompt(Long id);

    /**
     * 提示词分页：按类别/模板编码/名称（模糊）/状态过滤，空串 / null 自动忽略；选择器传 status=0 只取启用项
     */
    PageResult<PromptDO> getPromptPage(PromptPageReqDTO req);

    /**
     * 按模板编码查询全部不可变版本（版本倒序）
     */
    List<PromptDO> getPromptVersions(String templateCode);

}
