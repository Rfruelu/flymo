package cn.iocoder.flymo.module.flymoo.dal.mysql.sample;

import cn.iocoder.flymo.framework.common.pojo.PageResult;
import cn.iocoder.flymo.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.flymo.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo.SamplePageReqDTO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.sample.SampleDO;
import cn.iocoder.flymo.module.flymoo.enums.SampleStatusEnum;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

@Mapper
public interface SampleMapper extends BaseMapperX<SampleDO> {

    default SampleDO selectBySampleCode(String sampleCode) {
        return selectOne(SampleDO::getSampleCode, sampleCode);
    }

    default PageResult<SampleDO> selectPage(SamplePageReqDTO req, LocalDateTime now) {
        LambdaQueryWrapperX<SampleDO> wrapper = new LambdaQueryWrapperX<SampleDO>()
                .likeIfPresent(SampleDO::getSampleCode, req.getSampleCode())
                .likeIfPresent(SampleDO::getStyleNo, req.getStyleNo())
                .eqIfPresent(SampleDO::getColor, req.getColor())
                .eqIfPresent(SampleDO::getStatus, req.getStatus())
                .eqIfPresent(SampleDO::getLocationCode, req.getLocationCode())
                .likeIfPresent(SampleDO::getBorrower, req.getBorrower());
        if (Boolean.TRUE.equals(req.getOnlyOverdue())) {
            wrapper.eq(SampleDO::getStatus, SampleStatusEnum.BORROWED.getStatus())
                    .isNotNull(SampleDO::getBorrowDueTime)
                    .lt(SampleDO::getBorrowDueTime, now);
        }
        wrapper.orderByDesc(SampleDO::getId);
        return selectPage(req, wrapper);
    }

    default List<SampleDO> selectListForReturnBoard(LocalDateTime cutoff) {
        return selectList(new LambdaQueryWrapperX<SampleDO>()
                .in(SampleDO::getStatus, SampleStatusEnum.IN_BOARD.getStatus(), SampleStatusEnum.RETURNED.getStatus())
                .lt(SampleDO::getInStockTime, cutoff)
                .orderByAsc(SampleDO::getId));
    }

    default List<SampleDO> selectListByStyleNoAndColor(String styleNo, String color) {
        return selectList(new LambdaQueryWrapperX<SampleDO>()
                .eq(SampleDO::getStyleNo, styleNo)
                .eq(SampleDO::getColor, color)
                .ne(SampleDO::getStatus, SampleStatusEnum.RETURN_BOARD.getStatus())
                .orderByAsc(SampleDO::getId));
    }

    default List<SampleDO> selectListForInventory(String scopeLocation) {
        LambdaQueryWrapperX<SampleDO> wrapper = new LambdaQueryWrapperX<SampleDO>()
                .eqIfPresent(SampleDO::getLocationCode, scopeLocation);
        wrapper.ne(SampleDO::getStatus, SampleStatusEnum.RETURN_BOARD.getStatus());
        wrapper.orderByAsc(SampleDO::getId);
        return selectList(wrapper);
    }

    default List<SampleDO> selectListByStyleIds(Collection<Long> styleIds) {
        if (styleIds == null || styleIds.isEmpty()) {
            return List.of();
        }
        return selectList(new LambdaQueryWrapperX<SampleDO>()
                .in(SampleDO::getStyleId, styleIds)
                .orderByAsc(SampleDO::getId));
    }

    default List<SampleDO> selectListOverdue(Collection<Long> styleIds, LocalDateTime now) {
        if (styleIds != null && styleIds.isEmpty()) {
            return List.of();
        }
        LambdaQueryWrapper<SampleDO> wrapper = new LambdaQueryWrapperX<SampleDO>()
                .eq(SampleDO::getStatus, SampleStatusEnum.BORROWED.getStatus())
                .isNotNull(SampleDO::getBorrowDueTime);
        wrapper.lt(SampleDO::getBorrowDueTime, now);
        if (styleIds != null) {
            wrapper.in(SampleDO::getStyleId, styleIds);
        }
        return selectList(wrapper);
    }

    default int updateAfterTransition(SampleDO target) {
        return update(null, new LambdaUpdateWrapper<SampleDO>()
                .eq(SampleDO::getId, target.getId())
                .set(SampleDO::getStatus, target.getStatus())
                .set(SampleDO::getLocationCode, target.getLocationCode())
                .set(SampleDO::getBorrower, target.getBorrower())
                .set(SampleDO::getBorrowDueTime, target.getBorrowDueTime())
                .set(SampleDO::getBorrowedAt, target.getBorrowedAt()));
    }

}
