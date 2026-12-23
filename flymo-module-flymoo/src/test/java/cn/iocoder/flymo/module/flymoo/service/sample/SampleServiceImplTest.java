package cn.iocoder.flymo.module.flymoo.service.sample;

import cn.iocoder.flymo.framework.common.exception.ServiceException;
import cn.iocoder.flymo.framework.common.pojo.PageResult;
import cn.iocoder.flymo.framework.test.core.ut.BaseDbUnitTest;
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
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;

import java.time.LocalDateTime;
import java.util.List;

import static cn.iocoder.flymo.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link SampleServiceImpl} 的单元测试（H2 真实 DB，工单 044）
 */
@Import({SampleServiceImpl.class, FlymooProperties.class})
public class SampleServiceImplTest extends BaseDbUnitTest {

    @Resource
    private SampleServiceImpl sampleService;
    @Resource
    private SampleMapper sampleMapper;
    @Resource
    private SampleFlowMapper sampleFlowMapper;
    @Resource
    private LaunchStyleMapper styleMapper;
    @Resource
    private FlymooProperties properties;

    private LaunchStyleDO insertStyle(long processId, String styleNo, String styleName, String color) {
        LaunchStyleDO style = LaunchStyleDO.builder()
                .processId(processId).styleNo(styleNo).styleName(styleName).color(color).sort(0).build();
        styleMapper.insert(style);
        return style;
    }

    private SampleSaveReqDTO buildCreateReq(Long styleId, String code, String location) {
        SampleSaveReqDTO req = new SampleSaveReqDTO();
        req.setStyleId(styleId);
        req.setSampleCode(code);
        req.setLocationCode(location);
        req.setRemark("首批样衣");
        return req;
    }

    private SampleDO insertSample(LaunchStyleDO style, String code, int status, String location, LocalDateTime inStockTime) {
        SampleDO sample = SampleDO.builder()
                .sampleCode(code).styleId(style.getId()).processId(style.getProcessId())
                .styleNo(style.getStyleNo()).styleName(style.getStyleName()).color(style.getColor())
                .status(status).locationCode(location).borrower("").inStockTime(inStockTime).remark("")
                .build();
        sampleMapper.insert(sample);
        return sample;
    }

    private SampleTransitionReqDTO transitionReq(String code, String action) {
        SampleTransitionReqDTO req = new SampleTransitionReqDTO();
        req.setSampleCode(code);
        req.setAction(action);
        return req;
    }

    // ========== saveSample ==========

    @Test
    public void testSaveSample_create_copiesStyleAndRecordsCreateFlow() {
        LaunchStyleDO style = insertStyle(100L, "S001", "白色连衣裙", "白色");
        SampleSaveReqDTO req = buildCreateReq(style.getId(), " SY-001 ", "A-01");
        req.setStyleNo("S001");

        Long id = sampleService.saveSample(req);

        SampleDO sample = sampleMapper.selectById(id);
        assertEquals("SY-001", sample.getSampleCode());
        assertEquals(style.getId(), sample.getStyleId());
        assertEquals(100L, sample.getProcessId());
        assertEquals("S001", sample.getStyleNo());
        assertEquals("白色连衣裙", sample.getStyleName());
        assertEquals("白色", sample.getColor());
        assertEquals(SampleStatusEnum.IN_BOARD.getStatus(), sample.getStatus());
        assertEquals("A-01", sample.getLocationCode());
        assertEquals("", sample.getBorrower());
        assertNotNull(sample.getInStockTime());

        List<SampleFlowDO> flows = sampleFlowMapper.selectListBySampleId(id);
        assertEquals(1, flows.size());
        assertEquals(SampleActionEnum.CREATE.getAction(), flows.get(0).getAction());
        assertNull(flows.get(0).getFromStatus());
        assertEquals(SampleStatusEnum.IN_BOARD.getStatus(), flows.get(0).getToStatus());
        assertEquals("A-01", flows.get(0).getLocationCode());
        assertEquals("创建样衣", flows.get(0).getRemark());
    }

    @Test
    public void testSaveSample_create_invalidCode() {
        LaunchStyleDO style = insertStyle(100L, "S001", "白色连衣裙", "白色");

        assertServiceException(() -> sampleService.saveSample(buildCreateReq(style.getId(), "SY 001", "A-01")),
                SAMPLE_CODE_INVALID);
        assertServiceException(() -> sampleService.saveSample(buildCreateReq(style.getId(), "", "A-01")),
                SAMPLE_CODE_INVALID);
        assertEquals(0L, sampleMapper.selectCount());
    }

    @Test
    public void testSaveSample_create_invalidLocation() {
        LaunchStyleDO style = insertStyle(100L, "S001", "白色连衣裙", "白色");

        assertServiceException(() -> sampleService.saveSample(buildCreateReq(style.getId(), "SY-001", "")),
                SAMPLE_LOCATION_INVALID);
        assertServiceException(() -> sampleService.saveSample(buildCreateReq(style.getId(), "SY-001", "A 01")),
                SAMPLE_LOCATION_INVALID);
    }

    @Test
    public void testSaveSample_create_duplicateCode() {
        LaunchStyleDO style = insertStyle(100L, "S001", "白色连衣裙", "白色");
        sampleService.saveSample(buildCreateReq(style.getId(), "SY-001", "A-01"));

        assertServiceException(() -> sampleService.saveSample(buildCreateReq(style.getId(), "SY-001", "A-02")),
                SAMPLE_CODE_DUPLICATE);
        assertEquals(1L, sampleMapper.selectCount());
    }

    @Test
    public void testSaveSample_create_styleNotExists() {
        assertServiceException(() -> sampleService.saveSample(buildCreateReq(999L, "SY-001", "A-01")),
                SAMPLE_STYLE_NOT_EXISTS);
    }

    @Test
    public void testSaveSample_create_styleMismatch() {
        LaunchStyleDO style = insertStyle(100L, "S001", "白色连衣裙", "白色");
        SampleSaveReqDTO wrongNo = buildCreateReq(style.getId(), "SY-001", "A-01");
        wrongNo.setStyleNo("S999");
        assertServiceException(() -> sampleService.saveSample(wrongNo), SAMPLE_STYLE_MISMATCH);

        SampleSaveReqDTO wrongColor = buildCreateReq(style.getId(), "SY-002", "A-01");
        wrongColor.setColor("黑色");
        assertServiceException(() -> sampleService.saveSample(wrongColor), SAMPLE_STYLE_MISMATCH);
        assertEquals(0L, sampleMapper.selectCount());
    }

    @Test
    public void testSaveSample_update_success() {
        LaunchStyleDO style = insertStyle(100L, "S001", "白色连衣裙", "白色");
        Long id = sampleService.saveSample(buildCreateReq(style.getId(), "SY-001", "A-01"));

        SampleSaveReqDTO req = buildCreateReq(style.getId(), "SY-001-NEW", "B-02");
        req.setId(id);
        req.setRemark("换仓");
        Long updatedId = sampleService.saveSample(req);

        assertEquals(id, updatedId);
        SampleDO sample = sampleMapper.selectById(id);
        assertEquals("SY-001-NEW", sample.getSampleCode());
        assertEquals("B-02", sample.getLocationCode());
        assertEquals("换仓", sample.getRemark());
        assertEquals(1L, sampleMapper.selectCount());
    }

    @Test
    public void testSaveSample_update_styleImmutable() {
        LaunchStyleDO s1 = insertStyle(100L, "S001", "白色连衣裙", "白色");
        LaunchStyleDO s2 = insertStyle(100L, "S002", "黑色连衣裙", "黑色");
        Long id = sampleService.saveSample(buildCreateReq(s1.getId(), "SY-001", "A-01"));

        SampleSaveReqDTO req = buildCreateReq(s2.getId(), "SY-001", "A-01");
        req.setId(id);

        assertServiceException(() -> sampleService.saveSample(req), SAMPLE_STYLE_IMMUTABLE);
    }

    @Test
    public void testSaveSample_update_duplicateCode() {
        LaunchStyleDO style = insertStyle(100L, "S001", "白色连衣裙", "白色");
        sampleService.saveSample(buildCreateReq(style.getId(), "SY-001", "A-01"));
        Long second = sampleService.saveSample(buildCreateReq(style.getId(), "SY-002", "A-02"));

        SampleSaveReqDTO req = buildCreateReq(style.getId(), "SY-001", "A-02");
        req.setId(second);

        assertServiceException(() -> sampleService.saveSample(req), SAMPLE_CODE_DUPLICATE);
    }

    @Test
    public void testSaveSample_update_notExists() {
        LaunchStyleDO style = insertStyle(100L, "S001", "白色连衣裙", "白色");
        SampleSaveReqDTO req = buildCreateReq(style.getId(), "SY-001", "A-01");
        req.setId(999L);

        assertServiceException(() -> sampleService.saveSample(req), SAMPLE_NOT_EXISTS);
    }

    // ========== transitionSample ==========

    @Test
    public void testTransition_borrowAndReturn_shelve_traceable() {
        LaunchStyleDO style = insertStyle(100L, "S001", "白色连衣裙", "白色");
        Long id = sampleService.saveSample(buildCreateReq(style.getId(), "SY-001", "A-01"));
        LocalDateTime due = LocalDateTime.now().plusDays(3).withNano(0);

        SampleTransitionReqDTO borrow = transitionReq("SY-001", "BORROW");
        borrow.setBorrower("张三");
        borrow.setBorrowDueTime(due);
        borrow.setLocationCode("B-09");
        sampleService.transitionSample(11L, borrow);

        SampleDO borrowed = sampleMapper.selectById(id);
        assertEquals(SampleStatusEnum.BORROWED.getStatus(), borrowed.getStatus());
        assertEquals("张三", borrowed.getBorrower());
        assertEquals(due, borrowed.getBorrowDueTime());
        assertNotNull(borrowed.getBorrowedAt());
        assertEquals("B-09", borrowed.getLocationCode());

        sampleService.transitionSample(12L, transitionReq("SY-001", "RETURN"));

        SampleDO returned = sampleMapper.selectById(id);
        assertEquals(SampleStatusEnum.RETURNED.getStatus(), returned.getStatus());
        assertEquals("", returned.getBorrower());
        assertNull(returned.getBorrowDueTime());
        assertNull(returned.getBorrowedAt());

        sampleService.transitionSample(13L, transitionReq("SY-001", "SHELVE"));

        SampleDO shelved = sampleMapper.selectById(id);
        assertEquals(SampleStatusEnum.IN_BOARD.getStatus(), shelved.getStatus());

        List<SampleFlowRespDTO> flows = sampleService.getFlowList(id);
        // 倒序：SHELVE, RETURN, BORROW, CREATE
        assertEquals(4, flows.size());
        assertEquals("SHELVE", flows.get(0).getAction());
        assertEquals("归位", flows.get(0).getActionName());
        assertEquals(13L, flows.get(0).getOperatorId());
        assertEquals("RETURN", flows.get(1).getAction());
        assertEquals(12L, flows.get(1).getOperatorId());
        assertEquals("借出", flows.get(2).getActionName());
        assertEquals(11L, flows.get(2).getOperatorId());
        assertEquals("张三", flows.get(2).getBorrower());
        assertEquals(due, flows.get(2).getBorrowDueTime());
        assertEquals("B-09", flows.get(2).getLocationCode());
        assertEquals("板房", flows.get(2).getFromStatusName());
        assertEquals("借出", flows.get(2).getToStatusName());
        assertEquals("CREATE", flows.get(3).getAction());
    }

    @Test
    public void testTransition_borrow_missingBorrowerOrDue() {
        LaunchStyleDO style = insertStyle(100L, "S001", "白色连衣裙", "白色");
        sampleService.saveSample(buildCreateReq(style.getId(), "SY-001", "A-01"));

        SampleTransitionReqDTO noBorrower = transitionReq("SY-001", "BORROW");
        noBorrower.setBorrowDueTime(LocalDateTime.now().plusDays(1));
        assertServiceException(() -> sampleService.transitionSample(1L, noBorrower), SAMPLE_BORROWER_REQUIRED);

        SampleTransitionReqDTO noDue = transitionReq("SY-001", "BORROW");
        noDue.setBorrower("张三");
        assertServiceException(() -> sampleService.transitionSample(1L, noDue), SAMPLE_DUE_TIME_REQUIRED);
    }

    @Test
    public void testTransition_invalidTransitionsRejected() {
        LaunchStyleDO style = insertStyle(100L, "S001", "白色连衣裙", "白色");
        sampleService.saveSample(buildCreateReq(style.getId(), "SY-001", "A-01"));

        // 板房不能直接归还 / 归位
        assertServiceException(() -> sampleService.transitionSample(1L, transitionReq("SY-001", "RETURN")),
                SAMPLE_TRANSITION_INVALID);
        assertServiceException(() -> sampleService.transitionSample(1L, transitionReq("SY-001", "SHELVE")),
                SAMPLE_TRANSITION_INVALID);

        // 拍摄：板房 → 拍摄，拍摄态不能再次拍摄
        sampleService.transitionSample(1L, transitionReq("SY-001", "SHOOT"));
        assertServiceException(() -> sampleService.transitionSample(1L, transitionReq("SY-001", "SHOOT")),
                SAMPLE_TRANSITION_INVALID);

        // 非法动作与不存在样衣
        assertServiceException(() -> sampleService.transitionSample(1L, transitionReq("SY-001", "CREATE")),
                SAMPLE_TRANSITION_INVALID);
        assertServiceException(() -> sampleService.transitionSample(1L, transitionReq("SY-001", "UNKNOWN")),
                SAMPLE_TRANSITION_INVALID);
        assertServiceException(() -> sampleService.transitionSample(1L, transitionReq("NO-SUCH", "SHOOT")),
                SAMPLE_NOT_EXISTS);
    }

    @Test
    public void testTransition_returnBoard_requiresReasonAndAllowedStates() {
        LaunchStyleDO style = insertStyle(100L, "S001", "白色连衣裙", "白色");
        Long id = sampleService.saveSample(buildCreateReq(style.getId(), "SY-001", "A-01"));

        assertServiceException(() -> sampleService.transitionSample(1L, transitionReq("SY-001", "RETURN_BOARD")),
                SAMPLE_RETURN_BOARD_REASON_REQUIRED);

        SampleTransitionReqDTO req = transitionReq("SY-001", "RETURN_BOARD");
        req.setRemark("过季退板");
        sampleService.transitionSample(5L, req);
        SampleDO board = sampleMapper.selectById(id);
        assertEquals(SampleStatusEnum.RETURN_BOARD.getStatus(), board.getStatus());
        assertEquals("过季退板", sampleService.getFlowList(id).get(0).getRemark());

        // 退板后不可再借出/退板
        SampleTransitionReqDTO borrow = transitionReq("SY-001", "BORROW");
        borrow.setBorrower("张三");
        borrow.setBorrowDueTime(LocalDateTime.now().plusDays(1));
        assertServiceException(() -> sampleService.transitionSample(1L, borrow), SAMPLE_TRANSITION_INVALID);
        assertServiceException(() -> sampleService.transitionSample(1L, req), SAMPLE_TRANSITION_INVALID);
    }

    @Test
    public void testGetFlowList_sampleNotExists() {
        assertServiceException(() -> sampleService.getFlowList(999L), SAMPLE_NOT_EXISTS);
    }

    // ========== getSamplePage 超期 ==========

    @Test
    public void testGetSamplePage_overdueCalculationAndFilter() {
        LaunchStyleDO style = insertStyle(100L, "S001", "白色连衣裙", "白色");
        sampleService.saveSample(buildCreateReq(style.getId(), "SY-001", "A-01"));
        sampleService.saveSample(buildCreateReq(style.getId(), "SY-002", "A-01"));

        SampleTransitionReqDTO overdueBorrow = transitionReq("SY-001", "BORROW");
        overdueBorrow.setBorrower("张三");
        overdueBorrow.setBorrowDueTime(LocalDateTime.now().minusDays(2));
        sampleService.transitionSample(1L, overdueBorrow);

        SampleTransitionReqDTO onTimeBorrow = transitionReq("SY-002", "BORROW");
        onTimeBorrow.setBorrower("李四");
        onTimeBorrow.setBorrowDueTime(LocalDateTime.now().plusDays(2));
        sampleService.transitionSample(1L, onTimeBorrow);

        PageResult<SampleRespDTO> all = sampleService.getSamplePage(new SamplePageReqDTO());
        assertEquals(2L, all.getTotal());
        SampleRespDTO overdueRow = all.getList().stream()
                .filter(r -> "SY-001".equals(r.getSampleCode())).findFirst().orElseThrow();
        SampleRespDTO onTimeRow = all.getList().stream()
                .filter(r -> "SY-002".equals(r.getSampleCode())).findFirst().orElseThrow();
        assertTrue(overdueRow.getOverdue());
        assertEquals(2L, overdueRow.getOverdueDays());
        assertFalse(onTimeRow.getOverdue());
        assertEquals(0L, onTimeRow.getOverdueDays());

        SamplePageReqDTO onlyOverdue = new SamplePageReqDTO();
        onlyOverdue.setOnlyOverdue(true);
        PageResult<SampleRespDTO> filtered = sampleService.getSamplePage(onlyOverdue);
        assertEquals(1L, filtered.getTotal());
        assertEquals("SY-001", filtered.getList().get(0).getSampleCode());

        // 仅看超期不能命中已归还/拍摄的样衣
        sampleService.transitionSample(1L, transitionReq("SY-001", "RETURN"));
        assertEquals(0L, sampleService.getSamplePage(onlyOverdue).getTotal());
    }

    @Test
    public void testGetSamplePage_statusAndLocationFilters() {
        LaunchStyleDO style = insertStyle(100L, "S001", "白色连衣裙", "白色");
        sampleService.saveSample(buildCreateReq(style.getId(), "SY-001", "A-01"));
        sampleService.saveSample(buildCreateReq(style.getId(), "SY-002", "B-02"));
        sampleService.transitionSample(1L, transitionReq("SY-002", "SHOOT"));

        SamplePageReqDTO req = new SamplePageReqDTO();
        req.setStatus(SampleStatusEnum.SHOOTING.getStatus());
        PageResult<SampleRespDTO> page = sampleService.getSamplePage(req);
        assertEquals(1L, page.getTotal());
        assertEquals("SY-002", page.getList().get(0).getSampleCode());
        assertEquals("拍摄", page.getList().get(0).getStatusName());

        SamplePageReqDTO byLocation = new SamplePageReqDTO();
        byLocation.setLocationCode("A-01");
        assertEquals(1L, sampleService.getSamplePage(byLocation).getTotal());
    }

    // ========== style options ==========

    @Test
    public void testListStyleOptions() {
        LaunchStyleDO s1 = insertStyle(100L, "S001", "白色连衣裙", "白色");
        LaunchStyleDO s2 = insertStyle(100L, "S002", "黑色连衣裙", "黑色");

        List<SampleStyleOptionRespDTO> options = sampleService.listStyleOptions();

        assertEquals(2, options.size());
        assertEquals(s1.getId(), options.get(0).getId());
        assertEquals("S001", options.get(0).getStyleNo());
        assertEquals("白色", options.get(0).getColor());
        assertEquals(s2.getId(), options.get(1).getId());
    }

    // ========== 退板日期候选 ==========

    @Test
    public void testReturnBoardCandidates_defaultAndCustomThreshold() {
        LaunchStyleDO style = insertStyle(100L, "S001", "白色连衣裙", "白色");
        SampleDO old = insertSample(style, "SY-OLD", SampleStatusEnum.IN_BOARD.getStatus(), "A-01",
                LocalDateTime.now().minusDays(40));
        SampleDO fresh = insertSample(style, "SY-NEW", SampleStatusEnum.IN_BOARD.getStatus(), "A-02",
                LocalDateTime.now().minusDays(10));
        SampleDO returned = insertSample(style, "SY-RET", SampleStatusEnum.RETURNED.getStatus(), "A-03",
                LocalDateTime.now().minusDays(50));
        insertSample(style, "SY-BORROWED", SampleStatusEnum.BORROWED.getStatus(), "A-04",
                LocalDateTime.now().minusDays(60));
        insertSample(style, "SY-BOARD-OUT", SampleStatusEnum.RETURN_BOARD.getStatus(), "A-05",
                LocalDateTime.now().minusDays(70));

        // 默认阈值 30 天：板房/归还在库超 30 天的命中
        List<SampleReturnBoardCandidateRespDTO> candidates = sampleService.getReturnBoardCandidates(null);
        assertEquals(2, candidates.size());
        assertEquals(old.getId(), candidates.get(0).getSampleId());
        assertEquals("SY-OLD", candidates.get(0).getSampleCode());
        assertEquals(40L, candidates.get(0).getDaysInStock());
        assertTrue(candidates.get(0).getReason().contains("30"));
        assertEquals("板房", candidates.get(0).getStatusName());
        assertEquals(returned.getId(), candidates.get(1).getSampleId());

        // 自定义阈值 5 天：新样衣也命中
        List<SampleReturnBoardCandidateRespDTO> custom = sampleService.getReturnBoardCandidates(5);
        assertEquals(3, custom.size());
        assertTrue(custom.stream().anyMatch(c -> fresh.getId().equals(c.getSampleId())));

        assertServiceException(() -> sampleService.getReturnBoardCandidates(0), SAMPLE_RETURN_BOARD_DAYS_INVALID);
        assertServiceException(() -> sampleService.getReturnBoardCandidates(-1), SAMPLE_RETURN_BOARD_DAYS_INVALID);
    }

    // ========== 销量 CSV 规则预览 ==========

    @Test
    public void testSalesPreview_suggestionAndMatchedSamples() {
        LaunchStyleDO red = insertStyle(100L, "S001", "白色连衣裙", "红色");
        LaunchStyleDO blue = insertStyle(100L, "S002", "蓝色连衣裙", "蓝色");
        insertSample(red, "SY-R1", SampleStatusEnum.IN_BOARD.getStatus(), "A-01", LocalDateTime.now());
        insertSample(red, "SY-R2", SampleStatusEnum.RETURN_BOARD.getStatus(), "A-01", LocalDateTime.now());
        insertSample(blue, "SY-B1", SampleStatusEnum.IN_BOARD.getStatus(), "A-02", LocalDateTime.now());

        SampleSalesPreviewReqDTO req = new SampleSalesPreviewReqDTO();
        req.setCsvContent("styleNo,color,sales\nS001,红色,10\nS002,蓝色,60\n");
        SampleSalesPreviewRespDTO resp = sampleService.previewSalesRule(req);

        assertEquals(50, resp.getSalesThreshold());
        assertEquals(2, resp.getRows().size());
        assertEquals("RETURN_BOARD", resp.getRows().get(0).getSuggestion());
        assertEquals(List.of("SY-R1"), resp.getRows().get(0).getMatchedSampleCodes());
        assertEquals("KEEP", resp.getRows().get(1).getSuggestion());
        assertEquals(List.of("SY-B1"), resp.getRows().get(1).getMatchedSampleCodes());

        // 自定义阈值：10 不低于 5 → KEEP
        req.setSalesThreshold(5);
        resp = sampleService.previewSalesRule(req);
        assertEquals(5, resp.getSalesThreshold());
        assertEquals("KEEP", resp.getRows().get(0).getSuggestion());
    }

    @Test
    public void testSalesPreview_invalidCsvAndThreshold() {
        SampleSalesPreviewReqDTO req = new SampleSalesPreviewReqDTO();
        req.setCsvContent("S001,红色");
        assertSalesCsvInvalid(req);

        req.setCsvContent("S001,红色,abc");
        assertSalesCsvInvalid(req);

        req.setCsvContent("S001,红色,-1");
        assertSalesCsvInvalid(req);

        req.setCsvContent("S001,,10");
        assertSalesCsvInvalid(req);

        req.setCsvContent("S001,红色,10\nS001,红色,20");
        assertSalesCsvInvalid(req);

        req.setCsvContent("styleNo,color,sales\n");
        assertSalesCsvInvalid(req);

        SampleSalesPreviewReqDTO negativeThreshold = new SampleSalesPreviewReqDTO();
        negativeThreshold.setCsvContent("S001,红色,10");
        negativeThreshold.setSalesThreshold(-1);
        assertServiceException(() -> sampleService.previewSalesRule(negativeThreshold),
                SAMPLE_SALES_THRESHOLD_INVALID);
    }

    private void assertSalesCsvInvalid(SampleSalesPreviewReqDTO req) {
        ServiceException ex = assertThrows(ServiceException.class,
                () -> sampleService.previewSalesRule(req));
        assertEquals(SAMPLE_SALES_CSV_INVALID.getCode(), ex.getCode());
    }

}
