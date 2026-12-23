package cn.iocoder.flymo.module.flymoo.dal.mysql.process;

import cn.iocoder.flymo.framework.common.pojo.PageParam;
import cn.iocoder.flymo.framework.common.pojo.PageResult;
import cn.iocoder.flymo.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.flymo.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.process.LaunchProcessDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface LaunchProcessMapper extends BaseMapperX<LaunchProcessDO> {

    default LaunchProcessDO selectByBusinessKey(String businessKey) {
        return selectOne(LaunchProcessDO::getBusinessKey, businessKey);
    }

    default LaunchProcessDO selectByProcessInstanceId(String processInstanceId) {
        return selectOne(LaunchProcessDO::getProcessInstanceId, processInstanceId);
    }

    default PageResult<LaunchProcessDO> selectPage(PageParam pageParam, String businessKey,
                                                   String developYear, String mainPlatform, Integer status) {
        return selectPage(pageParam, new LambdaQueryWrapperX<LaunchProcessDO>()
                .likeIfPresent(LaunchProcessDO::getBusinessKey, businessKey)
                .eqIfPresent(LaunchProcessDO::getDevelopYear, developYear)
                .eqIfPresent(LaunchProcessDO::getMainPlatform, mainPlatform)
                .eqIfPresent(LaunchProcessDO::getStatus, status)
                .orderByDesc(LaunchProcessDO::getId));
    }


    default List<LaunchProcessDO> selectListForLedger(String businessKey, String developYear, String season,
                                                     String mainPlatform, Integer status) {
        return selectList(new LambdaQueryWrapperX<LaunchProcessDO>()
                .likeIfPresent(LaunchProcessDO::getBusinessKey, businessKey)
                .eqIfPresent(LaunchProcessDO::getDevelopYear, developYear)
                .eqIfPresent(LaunchProcessDO::getSeason, season)
                .eqIfPresent(LaunchProcessDO::getMainPlatform, mainPlatform)
                .eqIfPresent(LaunchProcessDO::getStatus, status)
                .orderByDesc(LaunchProcessDO::getId));
    }

}
