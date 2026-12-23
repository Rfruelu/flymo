package cn.iocoder.flymo.module.flymoo.dal.mysql.material;

import cn.iocoder.flymo.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.flymo.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.material.MaterialCategoryDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface MaterialCategoryMapper extends BaseMapperX<MaterialCategoryDO> {

    default MaterialCategoryDO selectByTypeAndName(Integer type, String name) {
        return selectOne(MaterialCategoryDO::getType, type, MaterialCategoryDO::getName, name);
    }

    default List<MaterialCategoryDO> selectListByType(Integer type) {
        return selectList(new LambdaQueryWrapperX<MaterialCategoryDO>()
                .eqIfPresent(MaterialCategoryDO::getType, type)
                .orderByAsc(MaterialCategoryDO::getSort)
                .orderByAsc(MaterialCategoryDO::getId));
    }

}