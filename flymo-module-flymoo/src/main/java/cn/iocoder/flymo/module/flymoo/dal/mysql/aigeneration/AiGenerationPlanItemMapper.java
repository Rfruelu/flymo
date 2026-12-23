package cn.iocoder.flymo.module.flymoo.dal.mysql.aigeneration;

import cn.iocoder.flymo.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.flymo.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationPlanItemDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface AiGenerationPlanItemMapper extends BaseMapperX<AiGenerationPlanItemDO> {

    default List<AiGenerationPlanItemDO> selectListByPlanId(Long planId) {
        return selectList(new LambdaQueryWrapperX<AiGenerationPlanItemDO>()
                .eq(AiGenerationPlanItemDO::getPlanId, planId)
                .orderByAsc(AiGenerationPlanItemDO::getItemIndex)
                .orderByAsc(AiGenerationPlanItemDO::getId));
    }

    default boolean updateTaskId(Long id, Long taskId) {
        return update(new LambdaUpdateWrapper<AiGenerationPlanItemDO>()
                .eq(AiGenerationPlanItemDO::getId, id)
                .set(AiGenerationPlanItemDO::getTaskId, taskId)
                .set(AiGenerationPlanItemDO::getUpdateTime, LocalDateTime.now())) > 0;
    }

}
