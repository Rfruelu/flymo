package cn.iocoder.flymo.module.flymoo.dal.mysql.style;

import cn.iocoder.flymo.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.flymo.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.style.LaunchStyleDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.Collection;
import java.util.List;

@Mapper
public interface LaunchStyleMapper extends BaseMapperX<LaunchStyleDO> {

    default List<LaunchStyleDO> selectListByProcessId(Long processId) {
        return selectList(LaunchStyleDO::getProcessId, processId);
    }

    default List<LaunchStyleDO> selectListAll() {
        return selectList(new LambdaQueryWrapperX<LaunchStyleDO>()
                .orderByAsc(LaunchStyleDO::getId));
    }

    default List<LaunchStyleDO> selectListByProcessIds(Collection<Long> processIds) {
        if (processIds == null || processIds.isEmpty()) {
            return List.of();
        }
        return selectList(new LambdaQueryWrapperX<LaunchStyleDO>()
                .in(LaunchStyleDO::getProcessId, processIds));
    }

    @Select("SELECT * FROM flymoo_launch_style WHERE process_id = #{processId}")
    List<LaunchStyleDO> selectListIncludingDeleted(Long processId);

    @Update("UPDATE flymoo_launch_style SET deleted = TRUE WHERE id = #{id}")
    int markDeleted(@Param("id") Long id);

    @Update("UPDATE flymoo_launch_style SET deleted = FALSE WHERE id = #{id}")
    int restore(@Param("id") Long id);

}
