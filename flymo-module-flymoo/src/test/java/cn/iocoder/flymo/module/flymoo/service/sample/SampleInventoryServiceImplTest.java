package cn.iocoder.flymo.module.flymoo.service.sample;

import cn.iocoder.flymo.framework.common.pojo.PageResult;
import cn.iocoder.flymo.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo.SampleInventoryCompleteReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo.SampleInventoryCreateReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo.SampleInventoryItemRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo.SampleInventoryPageReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo.SampleInventoryRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo.SampleInventoryScanReqDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.sample.SampleDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.sample.SampleInventoryDO;
import cn.iocoder.flymo.module.flymoo.dal.mysql.sample.SampleFlowMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.sample.SampleInventoryItemMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.sample.SampleInventoryMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.sample.SampleMapper;
import cn.iocoder.flymo.module.flymoo.enums.SampleActionEnum;
import cn.iocoder.flymo.module.flymoo.enums.SampleDiffTypeEnum;
import cn.iocoder.flymo.module.flymoo.enums.SampleInventoryStatusEnum;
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
 * {@link SampleInventoryServiceImpl} 的单元测试（H2 真实 DB，工单 044）
 */
@Import({SampleInventoryServiceImpl.class, SampleServiceImpl.class, FlymooProperties.class})
public class SampleInventoryServiceImplTest extends BaseDbUnitTest {

    @Resource
    private SampleInventoryServiceImpl inventoryService;
    @Resource
    private SampleMapper sampleMapper;
    @Resource
    private SampleInventoryMapper inventoryMapper;
    @Resource
    private SampleInventoryItemMapper itemMapper;
    @Resource
    private SampleFlowMapper flowMapper;

    private SampleDO insertSample(String code, int status, String location) {
        SampleDO sample = SampleDO.builder()
                .sampleCode(code).styleId(1L).processId(100L)
                .styleNo("S001").styleName("白色连衣裙").color("白色")
                .status(status).locationCode(location).borrower("")
                .inStockTime(LocalDateTime.now()).remark("")
                .build();
        sampleMapper.insert(sample);
        return sample;
    }

    private Long createInventory(String scope) {
        SampleInventoryCreateReqDTO req = new SampleInventoryCreateReqDTO();
        req.setScopeLocation(scope);
        req.setRemark("月度盘点");
        return inventoryService.createInventory(9L, req);
    }

    private SampleInventoryScanReqDTO scanReq(Long inventoryId, String code, String actualLocation) {
        SampleInventoryScanReqDTO req = new SampleInventoryScanReqDTO();
        req.setInventoryId(inventoryId);
        req.setSampleCode(code);
        req.setActualLocation(actualLocation);
        return req;
    }

    @Test
    public void testCreateInventory_snapshotsNonReturnBoardAndScope() {
        SampleDO s1 = insertSample("SY-001", SampleStatusEnum.IN_BOARD.getStatus(), "A-01");
        SampleDO s2 = insertSample("SY-002", SampleStatusEnum.BORROWED.getStatus(), "A-01");
        insertSample("SY-003", SampleStatusEnum.RETURN_BOARD.getStatus(), "A-01");
        insertSample("SY-004", SampleStatusEnum.IN_BOARD.getStatus(), "B-02");

        Long id = createInventory("A-01");

        SampleInventoryDO inventory = inventoryMapper.selectById(id);
        assertTrue(inventory.getInventoryNo().startsWith("INV-"));
        assertEquals("A-01", inventory.getScopeLocation());
        assertEquals(SampleInventoryStatusEnum.OPEN.getStatus(), inventory.getStatus());
        assertEquals(2, inventory.getItemCount());
        assertEquals(0, inventory.getScannedCount());
        assertEquals(0, inventory.getDiffCount());
        assertEquals(9L, inventory.getOperatorId());
        assertEquals("月度盘点", inventory.getRemark());

        SampleInventoryRespDTO detail = inventoryService.getInventory(id);
        assertEquals("进行中", detail.getStatusName());
        assertEquals(2, detail.getItems().size());
        assertEquals("SY-001", detail.getItems().get(0).getSampleCode());
        assertEquals("SY-002", detail.getItems().get(1).getSampleCode());
        assertEquals(s1.getId(), detail.getItems().get(0).getSampleId());
        assertEquals(s2.getId(), detail.getItems().get(1).getSampleId());
        assertEquals(SampleStatusEnum.BORROWED.getStatus(), detail.getItems().get(1).getExpectedStatus());
        assertEquals("借出", detail.getItems().get(1).getExpectedStatusName());
        assertEquals("A-01", detail.getItems().get(0).getExpectedLocation());
        assertFalse(detail.getItems().get(0).getScanned());
    }

    @Test
    public void testCreateInventory_blankScopeIncludesAllLocations() {
        insertSample("SY-001", SampleStatusEnum.IN_BOARD.getStatus(), "A-01");
        insertSample("SY-002", SampleStatusEnum.RETURNED.getStatus(), "B-02");
        insertSample("SY-003", SampleStatusEnum.RETURN_BOARD.getStatus(), "C-03");

        Long id = createInventory("");

        SampleInventoryRespDTO detail = inventoryService.getInventory(id);
        assertEquals(2, detail.getItemCount());
        assertEquals(2, detail.getItems().size());
        assertEquals("", detail.getScopeLocation());
    }

    @Test
    public void testCreateInventory_invalidScopeLocation() {
        SampleInventoryCreateReqDTO req = new SampleInventoryCreateReqDTO();
        req.setScopeLocation("A 01");
        assertServiceException(() -> inventoryService.createInventory(9L, req), SAMPLE_LOCATION_INVALID);
    }

    @Test
    public void testGetInventory_notExists() {
        assertServiceException(() -> inventoryService.getInventory(999L), SAMPLE_INVENTORY_NOT_EXISTS);
    }

    @Test
    public void testScan_defaultLocationAndFlowRecorded() {
        insertSample("SY-001", SampleStatusEnum.IN_BOARD.getStatus(), "A-01");
        Long inventoryId = createInventory("A-01");

        SampleInventoryScanReqDTO req = scanReq(inventoryId, "SY-001", "");
        req.setRemark("外观完好");
        inventoryService.scan(7L, req);

        SampleInventoryRespDTO detail = inventoryService.getInventory(inventoryId);
        assertEquals(1, detail.getScannedCount());
        SampleInventoryItemRespDTO item = detail.getItems().get(0);
        assertTrue(item.getScanned());
        assertEquals("A-01", item.getActualLocation());
        assertEquals(7L, item.getScanOperatorId());
        assertNotNull(item.getScanTime());
        assertEquals("外观完好", item.getRemark());

        var flows = flowMapper.selectListBySampleId(item.getSampleId());
        assertEquals(1, flows.size());
        assertEquals(SampleActionEnum.INVENTORY.getAction(), flows.get(0).getAction());
        assertEquals(7L, flows.get(0).getOperatorId());
        assertEquals("A-01", flows.get(0).getLocationCode());
        assertTrue(flows.get(0).getRemark().contains(detail.getInventoryNo()));
        assertTrue(flows.get(0).getRemark().contains("外观完好"));
    }

    @Test
    public void testScan_duplicateAndOutOfScopeAndInvalid() {
        SampleDO inScope = insertSample("SY-001", SampleStatusEnum.IN_BOARD.getStatus(), "A-01");
        insertSample("SY-002", SampleStatusEnum.IN_BOARD.getStatus(), "B-02");
        Long inventoryId = createInventory("A-01");

        inventoryService.scan(7L, scanReq(inventoryId, "SY-001", "C-03"));

        SampleInventoryRespDTO detail = inventoryService.getInventory(inventoryId);
        assertEquals("C-03", detail.getItems().get(0).getActualLocation());

        assertServiceException(() -> inventoryService.scan(7L, scanReq(inventoryId, "SY-001", "")),
                SAMPLE_INVENTORY_DUPLICATE_SCAN);
        assertServiceException(() -> inventoryService.scan(7L, scanReq(inventoryId, "SY-002", "")),
                SAMPLE_INVENTORY_SAMPLE_NOT_IN);
        assertServiceException(() -> inventoryService.scan(7L, scanReq(inventoryId, "NO-SUCH", "")),
                SAMPLE_NOT_EXISTS);
        assertServiceException(() -> inventoryService.scan(7L, scanReq(inventoryId, "SY-001", "bad loc")),
                SAMPLE_INVENTORY_DUPLICATE_SCAN);
        assertEquals("A-01", inScope.getLocationCode());
    }

    @Test
    public void testScan_invalidActualLocation() {
        insertSample("SY-001", SampleStatusEnum.IN_BOARD.getStatus(), "A-01");
        Long inventoryId = createInventory("A-01");

        assertServiceException(() -> inventoryService.scan(7L, scanReq(inventoryId, "SY-001", "bad loc")),
                SAMPLE_LOCATION_INVALID);
        assertEquals(0, inventoryService.getInventory(inventoryId).getScannedCount());
    }

    @Test
    public void testComplete_computesNormalLocationDiffMissing() {
        insertSample("SY-001", SampleStatusEnum.IN_BOARD.getStatus(), "A-01");
        insertSample("SY-002", SampleStatusEnum.IN_BOARD.getStatus(), "A-01");
        insertSample("SY-003", SampleStatusEnum.IN_BOARD.getStatus(), "A-01");
        Long inventoryId = createInventory("A-01");

        // SY-001 正常（默认账面仓位）、SY-002 位置差异、SY-003 未录入 → 盘亏
        inventoryService.scan(7L, scanReq(inventoryId, "SY-001", ""));
        inventoryService.scan(7L, scanReq(inventoryId, "SY-002", "C-03"));

        SampleInventoryCompleteReqDTO completeReq = new SampleInventoryCompleteReqDTO();
        completeReq.setInventoryId(inventoryId);
        inventoryService.complete(8L, completeReq);

        SampleInventoryRespDTO detail = inventoryService.getInventory(inventoryId);
        assertEquals(SampleInventoryStatusEnum.COMPLETED.getStatus(), detail.getStatus());
        assertEquals("已完成", detail.getStatusName());
        assertEquals(3, detail.getItemCount());
        assertEquals(2, detail.getScannedCount());
        assertEquals(2, detail.getDiffCount());
        assertEquals(8L, detail.getCompletedBy());
        assertNotNull(detail.getCompletedTime());

        List<SampleInventoryItemRespDTO> items = detail.getItems();
        assertEquals(SampleDiffTypeEnum.NORMAL.getType(), items.get(0).getDiffType());
        assertEquals("正常", items.get(0).getDiffTypeName());
        assertEquals(SampleDiffTypeEnum.LOCATION_DIFF.getType(), items.get(1).getDiffType());
        assertEquals("位置差异", items.get(1).getDiffTypeName());
        assertEquals(SampleDiffTypeEnum.MISSING.getType(), items.get(2).getDiffType());
        assertEquals("盘亏", items.get(2).getDiffTypeName());
    }

    @Test
    public void testComplete_closedInventoryRejectsFurtherOperations() {
        insertSample("SY-001", SampleStatusEnum.IN_BOARD.getStatus(), "A-01");
        Long inventoryId = createInventory("A-01");
        SampleInventoryCompleteReqDTO completeReq = new SampleInventoryCompleteReqDTO();
        completeReq.setInventoryId(inventoryId);
        inventoryService.complete(8L, completeReq);

        assertServiceException(() -> inventoryService.scan(7L, scanReq(inventoryId, "SY-001", "")),
                SAMPLE_INVENTORY_CLOSED);
        assertServiceException(() -> inventoryService.complete(8L, completeReq), SAMPLE_INVENTORY_CLOSED);
        assertServiceException(() -> inventoryService.complete(8L, new SampleInventoryCompleteReqDTO()),
                SAMPLE_INVENTORY_NOT_EXISTS);
    }

    @Test
    public void testEmptyInventory_canComplete() {
        insertSample("SY-001", SampleStatusEnum.IN_BOARD.getStatus(), "A-01");
        Long inventoryId = createInventory("Z-99");

        SampleInventoryCompleteReqDTO completeReq = new SampleInventoryCompleteReqDTO();
        completeReq.setInventoryId(inventoryId);
        inventoryService.complete(8L, completeReq);

        SampleInventoryRespDTO detail = inventoryService.getInventory(inventoryId);
        assertEquals(0, detail.getItemCount());
        assertEquals(0, detail.getScannedCount());
        assertEquals(0, detail.getDiffCount());
        assertEquals(SampleInventoryStatusEnum.COMPLETED.getStatus(), detail.getStatus());
        assertTrue(detail.getItems().isEmpty());
    }

    @Test
    public void testInventoryPage_filterAndPaging() {
        insertSample("SY-001", SampleStatusEnum.IN_BOARD.getStatus(), "A-01");
        Long first = createInventory("A-01");
        Long second = createInventory("A-01");
        SampleInventoryCompleteReqDTO completeReq = new SampleInventoryCompleteReqDTO();
        completeReq.setInventoryId(first);
        inventoryService.complete(8L, completeReq);

        PageResult<SampleInventoryRespDTO> all = inventoryService.getInventoryPage(new SampleInventoryPageReqDTO());
        assertEquals(2L, all.getTotal());
        assertEquals(second, all.getList().get(0).getId());
        assertNull(all.getList().get(0).getItems());

        SampleInventoryPageReqDTO completed = new SampleInventoryPageReqDTO();
        completed.setStatus(SampleInventoryStatusEnum.COMPLETED.getStatus());
        PageResult<SampleInventoryRespDTO> completedPage = inventoryService.getInventoryPage(completed);
        assertEquals(1L, completedPage.getTotal());
        assertEquals(first, completedPage.getList().get(0).getId());
        assertEquals("已完成", completedPage.getList().get(0).getStatusName());

        SampleInventoryRespDTO detail = inventoryService.getInventory(second);
        SampleInventoryPageReqDTO byNo = new SampleInventoryPageReqDTO();
        byNo.setInventoryNo(detail.getInventoryNo());
        assertEquals(1L, inventoryService.getInventoryPage(byNo).getTotal());
    }

}
