package cn.iocoder.flymo.module.flymoo.service.prompt;

import cn.iocoder.flymo.framework.common.util.object.BeanUtils;
import cn.iocoder.flymo.module.flymoo.controller.admin.prompt.vo.PromptCategorySaveReqDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.prompt.PromptCategoryDO;
import cn.iocoder.flymo.module.flymoo.dal.mysql.prompt.PromptCategoryMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.prompt.PromptMapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.util.List;

import static cn.iocoder.flymo.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.PROMPT_CATEGORY_HAS_PROMPT;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.PROMPT_CATEGORY_NOT_EXISTS;

/**
 * 提示词类别 Service 实现类
 */
@Service
@Validated
public class PromptCategoryServiceImpl implements PromptCategoryService {

    @Resource
    private PromptCategoryMapper promptCategoryMapper;

    @Resource
    private PromptMapper promptMapper;

    @Override
    public Long saveCategory(PromptCategorySaveReqDTO req) {
        // 1. 新增
        if (req.getId() == null) {
            PromptCategoryDO category = BeanUtils.toBean(req, PromptCategoryDO.class);
            promptCategoryMapper.insert(category);
            return category.getId();
        }
        // 2. 更新：校验存在
        validateCategoryExists(req.getId());
        promptCategoryMapper.updateById(BeanUtils.toBean(req, PromptCategoryDO.class));
        return req.getId();
    }

    @Override
    public void deleteCategory(Long id) {
        // 1. 校验存在
        validateCategoryExists(id);
        // 2. 类别下存在未删除提示词时拒删
        if (promptMapper.selectCountByCategoryId(id) > 0) {
            throw exception(PROMPT_CATEGORY_HAS_PROMPT);
        }
        // 3. 逻辑删除
        promptCategoryMapper.deleteById(id);
    }

    @Override
    public List<PromptCategoryDO> getCategoryList() {
        return promptCategoryMapper.selectListOrderById();
    }

    private PromptCategoryDO validateCategoryExists(Long id) {
        PromptCategoryDO category = promptCategoryMapper.selectById(id);
        if (category == null) {
            throw exception(PROMPT_CATEGORY_NOT_EXISTS);
        }
        return category;
    }

}