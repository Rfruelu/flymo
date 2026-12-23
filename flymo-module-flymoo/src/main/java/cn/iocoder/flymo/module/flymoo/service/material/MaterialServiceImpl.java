package cn.iocoder.flymo.module.flymoo.service.material;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.flymo.framework.common.enums.CommonStatusEnum;
import cn.iocoder.flymo.framework.common.pojo.PageResult;
import cn.iocoder.flymo.framework.common.util.object.BeanUtils;
import cn.iocoder.flymo.module.flymoo.controller.admin.material.vo.MaterialPageReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.material.vo.MaterialSaveReqDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.material.MaterialCategoryDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.material.MaterialDO;
import cn.iocoder.flymo.module.flymoo.dal.mysql.material.MaterialCategoryMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.material.MaterialMapper;
import cn.iocoder.flymo.module.flymoo.enums.MaterialSourceEnum;
import cn.iocoder.flymo.module.flymoo.enums.MaterialTypeEnum;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.util.Collection;
import java.util.List;

import static cn.iocoder.flymo.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.MATERIAL_CATEGORY_NOT_EXISTS;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.MATERIAL_NOT_EXISTS;

/**
 * 素材 Service 实现类
 */
@Service
@Validated
public class MaterialServiceImpl implements MaterialService {

    /**
     * AI 生成素材归入的分类名；type 必须为图片，materialType 冗余自分类 type
     */
    private static final String AI_CATEGORY_NAME = "AI生成";
    private static final int AI_CATEGORY_SORT = 90;

    @Resource
    private MaterialMapper materialMapper;

    @Resource
    private MaterialCategoryMapper materialCategoryMapper;

    @Override
    public Long saveMaterial(MaterialSaveReqDTO req) {
        // 1. 校验分类存在，materialType 冗余自分类 type（免 join 过滤）
        MaterialCategoryDO category = validateCategoryExists(req.getCategoryId());
        // 2. 新增
        if (req.getId() == null) {
            MaterialDO material = BeanUtils.toBean(req, MaterialDO.class);
            material.setMaterialType(category.getType());
            if (material.getSource() == null) {
                material.setSource(MaterialSourceEnum.UPLOAD.getSource());
            }
            materialMapper.insert(material);
            return material.getId();
        }
        // 3. 更新
        validateMaterialExists(req.getId());
        MaterialDO update = BeanUtils.toBean(req, MaterialDO.class);
        update.setMaterialType(category.getType());
        materialMapper.updateById(update);
        return req.getId();
    }

    @Override
    public void updateMaterialCategory(Long id, Long categoryId) {
        // 1. 校验素材、新分类存在
        validateMaterialExists(id);
        MaterialCategoryDO category = validateCategoryExists(categoryId);
        // 2. 改分类并同步冗余 materialType（重复调用结果一致，幂等）
        MaterialDO update = new MaterialDO();
        update.setId(id);
        update.setCategoryId(categoryId);
        update.setMaterialType(category.getType());
        materialMapper.updateById(update);
    }

    @Override
    public void deleteMaterial(Long id) {
        validateMaterialExists(id);
        // 逻辑删除
        materialMapper.deleteById(id);
    }

    @Override
    public Long registerAiGenerated(String name, String fileUrl, Integer width, Integer height) {
        return registerAiGenerated(name, fileUrl, width, height, MaterialTypeEnum.IMAGE.getType());
    }

    @Override
    public Long registerAiGenerated(String name, String fileUrl, Integer width, Integer height, Integer materialType) {
        MaterialCategoryDO category = getOrCreateAiCategory(materialType);
        MaterialDO material = MaterialDO.builder()
                .categoryId(category.getId())
                .materialType(category.getType())
                .name(StrUtil.nullToEmpty(name))
                .fileUrl(StrUtil.nullToEmpty(fileUrl))
                .resolution(width != null && height != null ? width + "x" + height : "")
                .source(MaterialSourceEnum.AI_GENERATED.getSource())
                .styleNo("").color("")
                .build();
        materialMapper.insert(material);
        return material.getId();
    }

    @Override
    public List<MaterialDO> getMaterialList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return List.of();
        }
        return materialMapper.selectList(MaterialDO::getId, ids);
    }

    @Override
    public PageResult<MaterialDO> getMaterialPage(MaterialPageReqDTO req) {
        return materialMapper.selectPage(req);
    }

    private MaterialCategoryDO getOrCreateAiCategory(Integer type) {
        MaterialCategoryDO category = materialCategoryMapper.selectByTypeAndName(type, AI_CATEGORY_NAME);
        if (category != null) {
            return category;
        }
        // 008-ddl.sql 已种入图片分类、010-ddl.sql 种入视频分类，此处兜底未执行种子脚本的环境
        category = MaterialCategoryDO.builder().name(AI_CATEGORY_NAME).type(type)
                .sort(AI_CATEGORY_SORT).status(CommonStatusEnum.ENABLE.getStatus()).build();
        materialCategoryMapper.insert(category);
        return category;
    }

    private MaterialCategoryDO validateCategoryExists(Long id) {
        MaterialCategoryDO category = materialCategoryMapper.selectById(id);
        if (category == null) {
            throw exception(MATERIAL_CATEGORY_NOT_EXISTS);
        }
        return category;
    }

    private MaterialDO validateMaterialExists(Long id) {
        MaterialDO material = materialMapper.selectById(id);
        if (material == null) {
            throw exception(MATERIAL_NOT_EXISTS);
        }
        return material;
    }

}