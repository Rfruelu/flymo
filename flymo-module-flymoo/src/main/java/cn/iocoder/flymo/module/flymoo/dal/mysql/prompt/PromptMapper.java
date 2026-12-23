package cn.iocoder.flymo.module.flymoo.dal.mysql.prompt;

import cn.iocoder.flymo.framework.common.pojo.PageResult;
import cn.iocoder.flymo.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.flymo.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.flymo.module.flymoo.controller.admin.prompt.vo.PromptPageReqDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.prompt.PromptDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface PromptMapper extends BaseMapperX<PromptDO> {

    /**
     * 分页条件：类别/模板编码/状态精确，名称模糊；空串 / null 由 xxxIfPresent 自动忽略
     */
    default PageResult<PromptDO> selectPage(PromptPageReqDTO req) {
        return selectPage(req, new LambdaQueryWrapperX<PromptDO>()
                .eqIfPresent(PromptDO::getCategoryId, req.getCategoryId())
                .eqIfPresent(PromptDO::getTemplateCode, req.getTemplateCode())
                .likeIfPresent(PromptDO::getName, req.getName())
                .eqIfPresent(PromptDO::getStatus, req.getStatus())
                .orderByDesc(PromptDO::getId));
    }

    default Long selectCountByCategoryId(Long categoryId) {
        return selectCount(PromptDO::getCategoryId, categoryId);
    }

    default Integer selectMaxVersion(String templateCode) {
        PromptDO latest = selectOne(new LambdaQueryWrapperX<PromptDO>()
                .eq(PromptDO::getTemplateCode, templateCode)
                .orderByDesc(PromptDO::getVersion)
                .last("LIMIT 1"));
        return latest == null || latest.getVersion() == null ? 0 : latest.getVersion();
    }

    default List<PromptDO> selectVersionsByTemplateCode(String templateCode) {
        return selectList(new LambdaQueryWrapperX<PromptDO>()
                .eq(PromptDO::getTemplateCode, templateCode)
                .orderByDesc(PromptDO::getVersion)
                .orderByDesc(PromptDO::getId));
    }

}
