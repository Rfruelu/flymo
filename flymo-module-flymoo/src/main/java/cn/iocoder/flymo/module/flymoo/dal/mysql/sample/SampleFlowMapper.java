package cn.iocoder.flymo.module.flymoo.dal.mysql.sample;

import cn.iocoder.flymo.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.flymo.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.sample.SampleFlowDO;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface SampleFlowMapper extends BaseMapperX<SampleFlowDO> {

    default List<SampleFlowDO> selectListByCreateTimeBetween(LocalDateTime start, LocalDateTime end) {
        return selectList(new LambdaQueryWrapperX<SampleFlowDO>()
                .ge(SampleFlowDO::getCreateTime, start)
                .lt(SampleFlowDO::getCreateTime, end)
                .orderByAsc(SampleFlowDO::getId));
    }

    default List<SampleFlowDO> selectListBySampleId(Long sampleId) {
        return selectList(new LambdaQueryWrapperX<SampleFlowDO>()
                .eq(SampleFlowDO::getSampleId, sampleId)
                .orderByDesc(SampleFlowDO::getId));
    }

}
