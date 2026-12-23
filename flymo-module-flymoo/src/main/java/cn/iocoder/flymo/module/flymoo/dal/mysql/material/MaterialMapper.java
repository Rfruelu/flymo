package cn.iocoder.flymo.module.flymoo.dal.mysql.material;

import cn.iocoder.flymo.framework.common.pojo.PageResult;
import cn.iocoder.flymo.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.flymo.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.flymo.module.flymoo.controller.admin.material.vo.MaterialPageReqDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.material.MaterialDO;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface MaterialMapper extends BaseMapperX<MaterialDO> {

    default PageResult<MaterialDO> selectPage(MaterialPageReqDTO req) {
        return selectPage(req, buildQueryWrapper(req));
    }

    /**
     * 分页条件：分类/类型/款号/颜色精确，名称模糊；空串 / null 由 xxxIfPresent 自动忽略
     */
    static LambdaQueryWrapperX<MaterialDO> buildQueryWrapper(MaterialPageReqDTO req) {
        return new LambdaQueryWrapperX<MaterialDO>()
                .eqIfPresent(MaterialDO::getCategoryId, req.getCategoryId())
                .eqIfPresent(MaterialDO::getMaterialType, req.getMaterialType())
                .likeIfPresent(MaterialDO::getName, req.getName())
                .eqIfPresent(MaterialDO::getStyleNo, req.getStyleNo())
                .eqIfPresent(MaterialDO::getColor, req.getColor())
                .orderByDesc(MaterialDO::getId);
    }

    default Long selectCountByCategoryId(Long categoryId) {
        return selectCount(MaterialDO::getCategoryId, categoryId);
    }

}