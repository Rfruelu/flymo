package cn.iocoder.flymo.module.flymoo.service.material;

import cn.iocoder.flymo.framework.common.pojo.PageResult;
import cn.iocoder.flymo.module.flymoo.controller.admin.material.vo.MaterialPageReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.material.vo.MaterialSaveReqDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.material.MaterialDO;
import jakarta.validation.Valid;

import java.util.Collection;
import java.util.List;

/**
 * 素材 Service 接口
 */
public interface MaterialService {

    /**
     * 保存素材：id 空=新增，非空=更新；materialType 冗余自所属分类的 type，source 缺省 1（上传）
     *
     * @param req 保存请求
     * @return 素材 id
     */
    Long saveMaterial(@Valid MaterialSaveReqDTO req);

    /**
     * 素材改分类（幂等）：同步更新 materialType 为新分类的 type
     *
     * @param id         素材 id
     * @param categoryId 新分类 id
     */
    void updateMaterialCategory(Long id, Long categoryId);

    /**
     * 删除素材（逻辑删除）
     *
     * @param id 素材 id
     */
    void deleteMaterial(Long id);

    /**
     * 登记 AI 生成素材：source=2，归入「AI生成」图片分类（不存在则创建），分辨率取实际像素
     *
     * @param name    素材名称
     * @param fileUrl 已转存到 infra 文件服务的访问路径
     * @param width   实际像素宽，允许空
     * @param height  实际像素高，允许空
     * @return 素材 id
     */
    Long registerAiGenerated(String name, String fileUrl, Integer width, Integer height);

    /**
     * 登记 AI 生成素材（指定类型）：source=2，归入「AI生成」对应类型分类（不存在则创建）。
     * 视频（materialType=2）不解析像素，resolution 落空串。
     *
     * @param name         素材名称
     * @param fileUrl      已转存到 infra 文件服务的访问路径
     * @param width        实际像素宽，允许空
     * @param height       实际像素高，允许空
     * @param materialType 素材类型（{@link cn.iocoder.flymo.module.flymoo.enums.MaterialTypeEnum}）
     * @return 素材 id
     */
    Long registerAiGenerated(String name, String fileUrl, Integer width, Integer height, Integer materialType);

    /**
     * 按 ID 批量查询素材（视频参考图 URL 解析用）；空集合返回空列表
     */
    List<MaterialDO> getMaterialList(Collection<Long> ids);

    /**
     * 素材分页：按分类/类型/名称（模糊）/款号/颜色过滤，空串 / null 自动忽略
     */
    PageResult<MaterialDO> getMaterialPage(MaterialPageReqDTO req);

}