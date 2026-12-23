package cn.iocoder.flymo.module.flymoo.service.aigeneration;

import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenerationCandidateRespDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationTaskDO;

import java.util.List;

/**
 * AI 生成候选结果管理与节点回写 Service 接口（031）
 */
public interface AiGenerationCandidateService {

    /**
     * 查询任务候选结果列表（含来源链）；旧任务无候选记录返回空列表
     */
    List<AiGenerationCandidateRespDTO> getCandidateList(Long taskId);

    /**
     * 选用候选结果：同任务其他已选用回退候选态，并将选中结果幂等回写节点输出
     */
    AiGenerationCandidateRespDTO select(Long taskId, Long candidateId);

    /**
     * 弃用候选结果；已选用候选需先选用其他候选替换，弃用已弃用候选幂等
     */
    Boolean discard(Long taskId, Long candidateId);

    /**
     * 上传精修素材替换生成结果：登记精修候选并自动选用回写节点输出（同素材幂等）
     */
    AiGenerationCandidateRespDTO addRefined(Long taskId, Long materialId);

    /**
     * 幂等回写当前已选用候选到节点输出；未选用时报错
     */
    Boolean writeBack(Long taskId);

    /**
     * 转存成功后登记生成候选（同一事务内调用）
     */
    void recordGeneratedCandidates(AiGenerationTaskDO task, List<GeneratedResult> results);

    /**
     * 转存结果描述（素材 ID / URL / 名称 / 分辨率）
     */
    record GeneratedResult(Long materialId, String fileUrl, String name, String resolution) {
    }

}
