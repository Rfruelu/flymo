package cn.iocoder.flymo.module.flymoo.dal.mysql.sample;

import cn.iocoder.flymo.framework.common.pojo.PageResult;
import cn.iocoder.flymo.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.flymo.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo.SampleInventoryPageReqDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.sample.SampleInventoryDO;
import cn.iocoder.flymo.module.flymoo.enums.SampleInventoryStatusEnum;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface SampleInventoryMapper extends BaseMapperX<SampleInventoryDO> {

    default List<SampleInventoryDO> selectListCompletedBetween(LocalDateTime start, LocalDateTime end) {
        return selectList(new LambdaQueryWrapperX<SampleInventoryDO>()
                .eq(SampleInventoryDO::getStatus, SampleInventoryStatusEnum.COMPLETED.getStatus())
                .ge(SampleInventoryDO::getCompletedTime, start)
                .lt(SampleInventoryDO::getCompletedTime, end)
                .orderByAsc(SampleInventoryDO::getId));
    }

    default PageResult<SampleInventoryDO> selectPage(SampleInventoryPageReqDTO req) {
        return selectPage(req, new LambdaQueryWrapperX<SampleInventoryDO>()
                .likeIfPresent(SampleInventoryDO::getInventoryNo, req.getInventoryNo())
                .eqIfPresent(SampleInventoryDO::getStatus, req.getStatus())
                .orderByDesc(SampleInventoryDO::getId));
    }

}
