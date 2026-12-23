package cn.iocoder.flymo.module.flymoo.service.nodeoutput;

import cn.iocoder.flymo.module.flymoo.controller.admin.nodeoutput.vo.ImageAssetDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.nodeoutput.vo.NodeOutputResolveReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.nodeoutput.vo.NodeOutputResolveRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.nodeoutput.vo.VideoAssetDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationTaskDO;
import jakarta.validation.Valid;

import java.util.List;

/**
 * 上新节点输出 Service 接口
 */
public interface LaunchNodeOutputService {

    /**
     * 解析数据引用：按（流程 + 来源节点 + 款式 + 输出编码）定位上游输出
     */
    NodeOutputResolveRespDTO resolve(@Valid NodeOutputResolveReqDTO req);

    /**
     * 回写 AI 生图结果：outputCode=images、dataType=ImageAsset[]，同唯一键覆盖上一批次
     *
     * @param task   AI 生成任务（提供流程/节点/款式/任务 id）
     * @param assets 图片资产列表
     */
    void upsertAiOutput(AiGenerationTaskDO task, List<ImageAssetDTO> assets);

    /**
     * 回写 AI 生视频结果：outputCode=videos、dataType=VideoAsset[]，同唯一键覆盖上一批次（010）
     *
     * @param task   AI 生成任务（提供流程/节点/款式/任务 id）
     * @param assets 视频资产列表
     */
    void upsertAiVideoOutput(AiGenerationTaskDO task, List<VideoAssetDTO> assets);

}