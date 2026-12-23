package cn.iocoder.flymo.module.flymoo.dal.mysql.sample;

import cn.iocoder.flymo.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.flymo.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.sample.SampleInventoryItemDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;

@Mapper
public interface SampleInventoryItemMapper extends BaseMapperX<SampleInventoryItemDO> {

    default List<SampleInventoryItemDO> selectListByInventoryId(Long inventoryId) {
        return selectList(new LambdaQueryWrapperX<SampleInventoryItemDO>()
                .eq(SampleInventoryItemDO::getInventoryId, inventoryId)
                .orderByAsc(SampleInventoryItemDO::getId));
    }

    default List<SampleInventoryItemDO> selectListByInventoryIds(Collection<Long> inventoryIds) {
        if (inventoryIds == null || inventoryIds.isEmpty()) {
            return List.of();
        }
        return selectList(new LambdaQueryWrapperX<SampleInventoryItemDO>()
                .in(SampleInventoryItemDO::getInventoryId, inventoryIds)
                .orderByAsc(SampleInventoryItemDO::getId));
    }

    default SampleInventoryItemDO selectByInventoryIdAndSampleId(Long inventoryId, Long sampleId) {
        return selectOne(new LambdaQueryWrapperX<SampleInventoryItemDO>()
                .eq(SampleInventoryItemDO::getInventoryId, inventoryId)
                .eq(SampleInventoryItemDO::getSampleId, sampleId));
    }

}
