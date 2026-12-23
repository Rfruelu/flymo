package cn.iocoder.flymo.module.flymoo.dal.mysql.prompt;

import cn.iocoder.flymo.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.flymo.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.prompt.PromptCategoryDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface PromptCategoryMapper extends BaseMapperX<PromptCategoryDO> {

    default List<PromptCategoryDO> selectListOrderById() {
        return selectList(new LambdaQueryWrapperX<PromptCategoryDO>()
                .orderByAsc(PromptCategoryDO::getId));
    }

}