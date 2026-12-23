package cn.iocoder.flymo.module.flymoo.service.material;

import cn.iocoder.flymo.framework.common.util.object.BeanUtils;
import cn.iocoder.flymo.module.flymoo.controller.admin.material.vo.MaterialCategorySaveReqDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.material.MaterialCategoryDO;
import cn.iocoder.flymo.module.flymoo.dal.mysql.material.MaterialCategoryMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.material.MaterialMapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.util.List;

import static cn.iocoder.flymo.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.*;

/**
 * 素材分类 Service 实现类
 */
@Service
@Validated
public class MaterialCategoryServiceImpl implements MaterialCategoryService {

    @Resource
    private MaterialCategoryMapper materialCategoryMapper;

    @Resource
    private MaterialMapper materialMapper;

    @Override
    public Long saveCategory(MaterialCategorySaveReqDTO req) {
        // 1. 新增：同 type 下同名查重后插入
        if (req.getId() == null) {
            validateNameUnique(null, req.getType(), req.getName());
            MaterialCategoryDO category = BeanUtils.toBean(req, MaterialCategoryDO.class);
            materialCategoryMapper.insert(category);
            return category.getId();
        }
        // 2. 更新：校验存在 + 同名查重（排除自身）
        validateCategoryExists(req.getId());
        validateNameUnique(req.getId(), req.getType(), req.getName());
        materialCategoryMapper.updateById(BeanUtils.toBean(req, MaterialCategoryDO.class));
        return req.getId();
    }

    @Override
    public void deleteCategory(Long id) {
        // 1. 校验存在
        validateCategoryExists(id);
        // 2. 分类下存在未删除素材时拒删
        if (materialMapper.selectCountByCategoryId(id) > 0) {
            throw exception(MATERIAL_CATEGORY_HAS_MATERIAL);
        }
        // 3. 逻辑删除
        materialCategoryMapper.deleteById(id);
    }

    @Override
    public List<MaterialCategoryDO> getCategoryList(Integer type) {
        return materialCategoryMapper.selectListByType(type);
    }

    private MaterialCategoryDO validateCategoryExists(Long id) {
        MaterialCategoryDO category = materialCategoryMapper.selectById(id);
        if (category == null) {
            throw exception(MATERIAL_CATEGORY_NOT_EXISTS);
        }
        return category;
    }

    private void validateNameUnique(Long id, Integer type, String name) {
        MaterialCategoryDO existing = materialCategoryMapper.selectByTypeAndName(type, name);
        if (existing != null && !existing.getId().equals(id)) {
            throw exception(MATERIAL_CATEGORY_NAME_DUPLICATE);
        }
    }

}