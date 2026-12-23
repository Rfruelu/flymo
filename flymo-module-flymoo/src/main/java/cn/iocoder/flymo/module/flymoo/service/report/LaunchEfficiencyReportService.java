package cn.iocoder.flymo.module.flymoo.service.report;

import cn.iocoder.flymo.module.flymoo.controller.admin.report.vo.LaunchEfficiencyReportReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.report.vo.LaunchEfficiencyReportRespDTO;

/**
 * 上新效率日报（只读聚合，不写任何业务表）
 */
public interface LaunchEfficiencyReportService {

    LaunchEfficiencyReportRespDTO getReport(LaunchEfficiencyReportReqDTO req);

}
