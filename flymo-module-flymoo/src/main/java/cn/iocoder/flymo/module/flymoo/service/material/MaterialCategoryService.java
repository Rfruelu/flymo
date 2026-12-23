package cn.iocoder.flymo.module.flymoo.service.material;

import cn.iocoder.flymo.module.flymoo.controller.admin.material.vo.MaterialCategorySaveReqDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.material.MaterialCategoryDO;
import jakarta.validation.Valid;

import java.util.List;

/**
 * 素材分类 Service 接口
 */
public interface MaterialCategoryService {

    /**
     * 保存素材分类：id 空=新增（同 type 下同名查重），非空=更新
     *
     * @param req 保存请求
     * @return 分类 id
     */
    Long saveCategory(@Valid MaterialCategorySaveReqDTO req);

    /**
     * 删除素材分类（逻辑删除）：分类下存在素材时拒删
     *
     * @param id 分类 id
     */
    void deleteCategory(Long id);

    /**
     * 获得素材分类列表，可按素材类型过滤
     *
     * @param type 素材类型：1 图片 2 视频；null 不过滤
     * @return 分类列表（按 sort 升序）
     */
    List<MaterialCategoryDO> getCategoryList(Integer type);

}