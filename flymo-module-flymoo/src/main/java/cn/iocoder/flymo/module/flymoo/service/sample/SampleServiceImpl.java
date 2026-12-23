package cn.iocoder.flymo.module.flymoo.service.sample;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.flymo.framework.common.pojo.PageResult;
import cn.iocoder.flymo.framework.common.util.object.BeanUtils;
import cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo.SampleFlowRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo.SamplePageReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo.SampleRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo.SampleReturnBoardCandidateRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo.SampleSalesPreviewReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo.SampleSalesPreviewRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo.SampleSaveReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo.SampleStyleOptionRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo.SampleTransitionReqDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.sample.SampleDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.sample.SampleFlowDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.style.LaunchStyleDO;
import cn.iocoder.flymo.module.flymoo.dal.mysql.sample.SampleFlowMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.sample.SampleMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.style.LaunchStyleMapper;
import cn.iocoder.flymo.module.flymoo.enums.SampleActionEnum;
import cn.iocoder.flymo.module.flymoo.enums.SampleStatusEnum;
import cn.iocoder.flymo.module.flymoo.framework.config.FlymooProperties;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import static cn.iocoder.flymo.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.*;

/**
 * 样衣档案与流转 Service 实现类（工单 044）
 */
@Service
@Validated
public class SampleServiceImpl implements SampleService {

    private static final Pattern CODE_PATTERN = Pattern.compile("^[A-Za-z0-9_-]{1,64}$");
    private static final int REMARK_MAX_LENGTH = 512;

    @Resource
    private SampleMapper sampleMapper;
    @Resource
    private SampleFlowMapper sampleFlowMapper;
    @Resource
    private LaunchStyleMapper styleMapper;
    @Resource
    private FlymooProperties properties;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long saveSample(SampleSaveReqDTO req) {
        String sampleCode = StrUtil.trimToEmpty(req.getSampleCode());
        validateCode(sampleCode);
        String locationCode = validateLocation(StrUtil.trimToEmpty(req.getLocationCode()), true);
        if (req.getId() == null) {
            if (sampleMapper.selectBySampleCode(sampleCode) != null) {
                throw exception(SAMPLE_CODE_DUPLICATE);
            }
            LaunchStyleDO style = validateStyleExists(req.getStyleId());
            validateStyleMatch(style, req.getStyleNo(), req.getColor());
            SampleDO sample = SampleDO.builder()
                    .sampleCode(sampleCode)
                    .styleId(style.getId())
                    .processId(style.getProcessId())
                    .styleNo(StrUtil.nullToEmpty(style.getStyleNo()))
                    .styleName(StrUtil.nullToEmpty(style.getStyleName()))
                    .color(StrUtil.nullToEmpty(style.getColor()))
                    .status(SampleStatusEnum.IN_BOARD.getStatus())
                    .locationCode(locationCode)
                    .borrower("")
                    .inStockTime(LocalDateTime.now())
                    .remark(trimRemark(req.getRemark()))
                    .build();
            sampleMapper.insert(sample);
            insertFlow(sample, SampleActionEnum.CREATE, null, sample.getStatus(),
                    sample.getLocationCode(), "", null, "创建样衣", 0L);
            return sample.getId();
        }
        SampleDO existing = validateSampleExists(req.getId());
        if (!existing.getStyleId().equals(req.getStyleId())) {
            throw exception(SAMPLE_STYLE_IMMUTABLE);
        }
        LaunchStyleDO style = validateStyleExists(existing.getStyleId());
        validateStyleMatch(style, req.getStyleNo(), req.getColor());
        if (!existing.getSampleCode().equals(sampleCode) && sampleMapper.selectBySampleCode(sampleCode) != null) {
            throw exception(SAMPLE_CODE_DUPLICATE);
        }
        SampleDO update = new SampleDO();
        update.setId(existing.getId());
        update.setSampleCode(sampleCode);
        update.setLocationCode(locationCode);
        update.setRemark(trimRemark(req.getRemark()));
        sampleMapper.updateById(update);
        return existing.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void transitionSample(Long operatorId, SampleTransitionReqDTO req) {
        SampleDO sample = sampleMapper.selectBySampleCode(StrUtil.trimToEmpty(req.getSampleCode()));
        if (sample == null) {
            throw exception(SAMPLE_NOT_EXISTS);
        }
        SampleActionEnum action = SampleActionEnum.of(req.getAction());
        if (action == null || action == SampleActionEnum.CREATE || action == SampleActionEnum.INVENTORY) {
            throw exception(SAMPLE_TRANSITION_INVALID);
        }
        Integer from = sample.getStatus();
        Integer to;
        String location = StrUtil.isBlank(req.getLocationCode())
                ? sample.getLocationCode()
                : validateLocation(StrUtil.trimToEmpty(req.getLocationCode()), true);
        String borrower = "";
        LocalDateTime dueTime = null;
        LocalDateTime borrowedAt = null;
        String remark = trimRemark(req.getRemark());
        switch (action) {
            case BORROW -> {
                if (!isIn(from, SampleStatusEnum.IN_BOARD, SampleStatusEnum.RETURNED)) {
                    throw exception(SAMPLE_TRANSITION_INVALID);
                }
                borrower = StrUtil.trimToEmpty(req.getBorrower());
                if (borrower.isEmpty()) {
                    throw exception(SAMPLE_BORROWER_REQUIRED);
                }
                if (borrower.length() > 64) {
                    throw exception(SAMPLE_TRANSITION_INVALID);
                }
                if (req.getBorrowDueTime() == null) {
                    throw exception(SAMPLE_DUE_TIME_REQUIRED);
                }
                dueTime = req.getBorrowDueTime();
                borrowedAt = LocalDateTime.now();
                to = SampleStatusEnum.BORROWED.getStatus();
            }
            case SHOOT -> {
                if (!isIn(from, SampleStatusEnum.IN_BOARD, SampleStatusEnum.RETURNED)) {
                    throw exception(SAMPLE_TRANSITION_INVALID);
                }
                to = SampleStatusEnum.SHOOTING.getStatus();
            }
            case RETURN -> {
                if (!isIn(from, SampleStatusEnum.BORROWED, SampleStatusEnum.SHOOTING)) {
                    throw exception(SAMPLE_TRANSITION_INVALID);
                }
                to = SampleStatusEnum.RETURNED.getStatus();
            }
            case SHELVE -> {
                if (!isIn(from, SampleStatusEnum.RETURNED)) {
                    throw exception(SAMPLE_TRANSITION_INVALID);
                }
                to = SampleStatusEnum.IN_BOARD.getStatus();
            }
            case RETURN_BOARD -> {
                if (!isIn(from, SampleStatusEnum.IN_BOARD, SampleStatusEnum.RETURNED)) {
                    throw exception(SAMPLE_TRANSITION_INVALID);
                }
                if (remark.isEmpty()) {
                    throw exception(SAMPLE_RETURN_BOARD_REASON_REQUIRED);
                }
                to = SampleStatusEnum.RETURN_BOARD.getStatus();
            }
            default -> throw exception(SAMPLE_TRANSITION_INVALID);
        }
        SampleDO target = new SampleDO();
        target.setId(sample.getId());
        target.setStatus(to);
        target.setLocationCode(location);
        target.setBorrower(borrower);
        target.setBorrowDueTime(dueTime);
        target.setBorrowedAt(borrowedAt);
        sampleMapper.updateAfterTransition(target);
        SampleDO flowSample = SampleDO.builder().id(sample.getId()).sampleCode(sample.getSampleCode()).build();
        insertFlow(flowSample, action, from, to, location, borrower, dueTime, remark, operatorId != null ? operatorId : 0L);
    }

    @Override
    public PageResult<SampleRespDTO> getSamplePage(SamplePageReqDTO req) {
        LocalDateTime now = LocalDateTime.now();
        PageResult<SampleDO> page = sampleMapper.selectPage(req, now);
        List<SampleRespDTO> list = new ArrayList<>(page.getList().size());
        for (SampleDO sample : page.getList()) {
            list.add(buildResp(sample, now));
        }
        return new PageResult<>(list, page.getTotal());
    }

    @Override
    public List<SampleFlowRespDTO> getFlowList(Long sampleId) {
        validateSampleExists(sampleId);
        List<SampleFlowRespDTO> result = new ArrayList<>();
        for (SampleFlowDO flow : sampleFlowMapper.selectListBySampleId(sampleId)) {
            SampleFlowRespDTO dto = BeanUtils.toBean(flow, SampleFlowRespDTO.class);
            SampleActionEnum action = SampleActionEnum.of(flow.getAction());
            dto.setActionName(action != null ? action.getName() : flow.getAction());
            dto.setFromStatusName(flow.getFromStatus() != null ? SampleStatusEnum.nameOf(flow.getFromStatus()) : "");
            dto.setToStatusName(SampleStatusEnum.nameOf(flow.getToStatus()));
            result.add(dto);
        }
        return result;
    }

    @Override
    public List<SampleStyleOptionRespDTO> listStyleOptions() {
        return BeanUtils.toBean(styleMapper.selectListAll(), SampleStyleOptionRespDTO.class);
    }

    @Override
    public List<SampleReturnBoardCandidateRespDTO> getReturnBoardCandidates(Integer days) {
        int threshold = days != null ? days : properties.getSample().getReturnBoardDays();
        if (threshold <= 0) {
            throw exception(SAMPLE_RETURN_BOARD_DAYS_INVALID);
        }
        LocalDateTime now = LocalDateTime.now();
        List<SampleDO> samples = sampleMapper.selectListForReturnBoard(now.minusDays(threshold));
        List<SampleReturnBoardCandidateRespDTO> result = new ArrayList<>(samples.size());
        for (SampleDO sample : samples) {
            long daysInStock = sample.getInStockTime() != null
                    ? Math.max(0, Duration.between(sample.getInStockTime(), now).toDays()) : 0;
            SampleReturnBoardCandidateRespDTO dto = BeanUtils.toBean(sample, SampleReturnBoardCandidateRespDTO.class);
            dto.setSampleId(sample.getId());
            dto.setStatusName(SampleStatusEnum.nameOf(sample.getStatus()));
            dto.setDaysInStock(daysInStock);
            dto.setReason("入库已 " + daysInStock + " 天，超过阈值 " + threshold + " 天");
            result.add(dto);
        }
        return result;
    }

    @Override
    public SampleSalesPreviewRespDTO previewSalesRule(SampleSalesPreviewReqDTO req) {
        int threshold = req.getSalesThreshold() != null
                ? req.getSalesThreshold() : properties.getSample().getSalesThreshold();
        if (threshold < 0) {
            throw exception(SAMPLE_SALES_THRESHOLD_INVALID);
        }
        String[] lines = req.getCsvContent().split("\\r?\\n");
        boolean headerChecked = false;
        Set<String> seen = new HashSet<>();
        List<SampleSalesPreviewRespDTO.Row> rows = new ArrayList<>();
        for (int i = 0; i < lines.length; i++) {
            int lineNo = i + 1;
            String line = lines[i].trim();
            if (line.isEmpty()) {
                continue;
            }
            String[] cols = line.split(",", -1);
            if (!headerChecked) {
                headerChecked = true;
                if (cols.length == 3 && "styleNo".equalsIgnoreCase(cols[0].trim())
                        && "color".equalsIgnoreCase(cols[1].trim())
                        && "sales".equalsIgnoreCase(cols[2].trim())) {
                    continue;
                }
            }
            if (cols.length != 3) {
                throw exception(SAMPLE_SALES_CSV_INVALID, "第 " + lineNo + " 行应为 styleNo,color,sales 三列");
            }
            String styleNo = cols[0].trim();
            String color = cols[1].trim();
            String salesText = cols[2].trim();
            if (styleNo.isEmpty() || color.isEmpty()) {
                throw exception(SAMPLE_SALES_CSV_INVALID, "第 " + lineNo + " 行款号或颜色为空");
            }
            int sales;
            try {
                sales = Integer.parseInt(salesText);
            } catch (NumberFormatException e) {
                throw exception(SAMPLE_SALES_CSV_INVALID, "第 " + lineNo + " 行销量不是整数");
            }
            if (sales < 0) {
                throw exception(SAMPLE_SALES_CSV_INVALID, "第 " + lineNo + " 行销量不能为负数");
            }
            if (!seen.add(styleNo + "\u0000" + color)) {
                throw exception(SAMPLE_SALES_CSV_INVALID, "第 " + lineNo + " 行款号+颜色重复");
            }
            SampleSalesPreviewRespDTO.Row row = new SampleSalesPreviewRespDTO.Row();
            row.setLineNo(lineNo);
            row.setStyleNo(styleNo);
            row.setColor(color);
            row.setSales(sales);
            row.setSuggestion(sales < threshold ? "RETURN_BOARD" : "KEEP");
            row.setMatchedSampleCodes(sampleMapper.selectListByStyleNoAndColor(styleNo, color).stream()
                    .map(SampleDO::getSampleCode).toList());
            rows.add(row);
        }
        if (rows.isEmpty()) {
            throw exception(SAMPLE_SALES_CSV_INVALID, "没有有效数据行");
        }
        SampleSalesPreviewRespDTO resp = new SampleSalesPreviewRespDTO();
        resp.setSalesThreshold(threshold);
        resp.setRows(rows);
        return resp;
    }

    private SampleRespDTO buildResp(SampleDO sample, LocalDateTime now) {
        SampleRespDTO dto = BeanUtils.toBean(sample, SampleRespDTO.class);
        dto.setStatusName(SampleStatusEnum.nameOf(sample.getStatus()));
        boolean overdue = sample.getStatus() != null
                && sample.getStatus().equals(SampleStatusEnum.BORROWED.getStatus())
                && sample.getBorrowDueTime() != null
                && sample.getBorrowDueTime().isBefore(now);
        dto.setOverdue(overdue);
        dto.setOverdueDays(overdue ? Math.max(0, Duration.between(sample.getBorrowDueTime(), now).toDays()) : 0L);
        return dto;
    }

    private void insertFlow(SampleDO sample, SampleActionEnum action, Integer fromStatus, Integer toStatus,
                            String locationCode, String borrower, LocalDateTime borrowDueTime,
                            String remark, Long operatorId) {
        SampleFlowDO flow = SampleFlowDO.builder()
                .sampleId(sample.getId())
                .sampleCode(StrUtil.nullToEmpty(sample.getSampleCode()))
                .action(action.getAction())
                .fromStatus(fromStatus)
                .toStatus(toStatus)
                .operatorId(operatorId != null ? operatorId : 0L)
                .locationCode(StrUtil.nullToEmpty(locationCode))
                .borrower(StrUtil.nullToEmpty(borrower))
                .borrowDueTime(borrowDueTime)
                .remark(StrUtil.nullToEmpty(remark))
                .build();
        sampleFlowMapper.insert(flow);
    }

    private LaunchStyleDO validateStyleExists(Long styleId) {
        LaunchStyleDO style = styleMapper.selectById(styleId);
        if (style == null) {
            throw exception(SAMPLE_STYLE_NOT_EXISTS);
        }
        return style;
    }

    private void validateStyleMatch(LaunchStyleDO style, String styleNo, String color) {
        if (StrUtil.isNotBlank(styleNo) && !styleNo.trim().equals(StrUtil.nullToEmpty(style.getStyleNo()))) {
            throw exception(SAMPLE_STYLE_MISMATCH);
        }
        if (StrUtil.isNotBlank(color) && !color.trim().equals(StrUtil.nullToEmpty(style.getColor()))) {
            throw exception(SAMPLE_STYLE_MISMATCH);
        }
    }

    private SampleDO validateSampleExists(Long id) {
        SampleDO sample = sampleMapper.selectById(id);
        if (sample == null) {
            throw exception(SAMPLE_NOT_EXISTS);
        }
        return sample;
    }

    private void validateCode(String sampleCode) {
        if (!CODE_PATTERN.matcher(sampleCode).matches()) {
            throw exception(SAMPLE_CODE_INVALID);
        }
    }

    private String validateLocation(String locationCode, boolean required) {
        if (StrUtil.isBlank(locationCode)) {
            if (required) {
                throw exception(SAMPLE_LOCATION_INVALID);
            }
            return "";
        }
        if (!CODE_PATTERN.matcher(locationCode).matches()) {
            throw exception(SAMPLE_LOCATION_INVALID);
        }
        return locationCode;
    }

    private String trimRemark(String remark) {
        String value = StrUtil.trimToEmpty(remark);
        if (value.length() > REMARK_MAX_LENGTH) {
            throw exception(SAMPLE_TRANSITION_INVALID);
        }
        return value;
    }

    private boolean isIn(Integer status, SampleStatusEnum... allowed) {
        for (SampleStatusEnum item : allowed) {
            if (item.getStatus().equals(status)) {
                return true;
            }
        }
        return false;
    }

}
