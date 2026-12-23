package cn.iocoder.flymo.module.flymoo.service.sample;

import cn.iocoder.flymo.framework.common.pojo.PageResult;
import cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo.SampleFlowRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo.SamplePageReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo.SampleRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo.SampleReturnBoardCandidateRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo.SampleSalesPreviewReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo.SampleSalesPreviewRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo.SampleSaveReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo.SampleStyleOptionRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo.SampleTransitionReqDTO;

import java.util.List;

/**
 * 样衣档案与流转 Service 接口（工单 044）
 */
public interface SampleService {

    Long saveSample(SampleSaveReqDTO req);

    void transitionSample(Long operatorId, SampleTransitionReqDTO req);

    PageResult<SampleRespDTO> getSamplePage(SamplePageReqDTO req);

    List<SampleFlowRespDTO> getFlowList(Long sampleId);

    List<SampleStyleOptionRespDTO> listStyleOptions();

    List<SampleReturnBoardCandidateRespDTO> getReturnBoardCandidates(Integer days);

    SampleSalesPreviewRespDTO previewSalesRule(SampleSalesPreviewReqDTO req);

}
