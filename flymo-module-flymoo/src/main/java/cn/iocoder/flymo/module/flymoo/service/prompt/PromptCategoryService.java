package cn.iocoder.flymo.module.flymoo.service.prompt;

import cn.iocoder.flymo.module.flymoo.controller.admin.prompt.vo.PromptCategorySaveReqDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.prompt.PromptCategoryDO;
import jakarta.validation.Valid;

import java.util.List;

/**
 * 提示词类别 Service 接口
 */
public interface PromptCategoryService {

    /**
     * 保存提示词类别：id 空=新增，非空=更新
     *
     * @param req 保存请求
     * @return 类别 id
     */
    Long saveCategory(@Valid PromptCategorySaveReqDTO req);

    /**
     * 删除提示词类别（逻辑删除）：类别下存在提示词时拒删
     *
     * @param id 类别 id
     */
    void deleteCategory(Long id);

    /**
     * 获得提示词类别列表（按 id 升序）
     *
     * @return 类别列表
     */
    List<PromptCategoryDO> getCategoryList();

}