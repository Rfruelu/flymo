package cn.iocoder.flymo.module.flymoo.service.sample;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.flymo.framework.common.pojo.PageResult;
import cn.iocoder.flymo.framework.common.util.object.BeanUtils;
import cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo.SampleInventoryCompleteReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo.SampleInventoryCreateReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo.SampleInventoryItemRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo.SampleInventoryPageReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo.SampleInventoryRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.sample.vo.SampleInventoryScanReqDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.sample.SampleDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.sample.SampleFlowDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.sample.SampleInventoryDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.sample.SampleInventoryItemDO;
import cn.iocoder.flymo.module.flymoo.dal.mysql.sample.SampleFlowMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.sample.SampleInventoryItemMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.sample.SampleInventoryMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.sample.SampleMapper;
import cn.iocoder.flymo.module.flymoo.enums.SampleActionEnum;
import cn.iocoder.flymo.module.flymoo.enums.SampleDiffTypeEnum;
import cn.iocoder.flymo.module.flymoo.enums.SampleInventoryStatusEnum;
import cn.iocoder.flymo.module.flymoo.enums.SampleStatusEnum;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

import static cn.iocoder.flymo.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.*;

/**
 * 样衣盘点 Service 实现类（工单 044）
 */
@Service
@Validated
public class SampleInventoryServiceImpl implements SampleInventoryService {

    private static final Pattern CODE_PATTERN = Pattern.compile("^[A-Za-z0-9_-]{1,64}$");
    private static final DateTimeFormatter INVENTORY_NO_TIME = DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS");
    private static final int REMARK_MAX_LENGTH = 512;

    @Resource
    private SampleMapper sampleMapper;
    @Resource
    private SampleFlowMapper sampleFlowMapper;
    @Resource
    private SampleInventoryMapper sampleInventoryMapper;
    @Resource
    private SampleInventoryItemMapper sampleInventoryItemMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createInventory(Long operatorId, SampleInventoryCreateReqDTO req) {
        String scope = StrUtil.trimToEmpty(req.getScopeLocation());
        if (!scope.isEmpty() && !CODE_PATTERN.matcher(scope).matches()) {
            throw exception(SAMPLE_LOCATION_INVALID);
        }
        String remark = trimRemark(req.getRemark());
        List<SampleDO> samples = sampleMapper.selectListForInventory(scope.isEmpty() ? null : scope);
        SampleInventoryDO inventory = SampleInventoryDO.builder()
                .inventoryNo(nextInventoryNo())
                .scopeLocation(scope)
                .status(SampleInventoryStatusEnum.OPEN.getStatus())
                .itemCount(samples.size())
                .scannedCount(0)
                .diffCount(0)
                .operatorId(operatorId != null ? operatorId : 0L)
                .remark(remark)
                .build();
        sampleInventoryMapper.insert(inventory);
        for (SampleDO sample : samples) {
            SampleInventoryItemDO item = SampleInventoryItemDO.builder()
                    .inventoryId(inventory.getId())
                    .sampleId(sample.getId())
                    .sampleCode(sample.getSampleCode())
                    .expectedStatus(sample.getStatus())
                    .expectedLocation(StrUtil.nullToEmpty(sample.getLocationCode()))
                    .scanned(false)
                    .actualLocation("")
                    .diffType("")
                    .remark("")
                    .build();
            sampleInventoryItemMapper.insert(item);
        }
        return inventory.getId();
    }

    @Override
    public PageResult<SampleInventoryRespDTO> getInventoryPage(SampleInventoryPageReqDTO req) {
        PageResult<SampleInventoryDO> page = sampleInventoryMapper.selectPage(req);
        List<SampleInventoryRespDTO> list = new ArrayList<>(page.getList().size());
        for (SampleInventoryDO inventory : page.getList()) {
            list.add(buildInventoryResp(inventory, false));
        }
        return new PageResult<>(list, page.getTotal());
    }

    @Override
    public SampleInventoryRespDTO getInventory(Long id) {
        SampleInventoryDO inventory = validateInventoryExists(id);
        return buildInventoryResp(inventory, true);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void scan(Long operatorId, SampleInventoryScanReqDTO req) {
        SampleInventoryDO inventory = validateOpenInventory(req.getInventoryId());
        String sampleCode = StrUtil.trimToEmpty(req.getSampleCode());
        SampleDO sample = sampleMapper.selectBySampleCode(sampleCode);
        if (sample == null) {
            throw exception(SAMPLE_NOT_EXISTS);
        }
        SampleInventoryItemDO item = sampleInventoryItemMapper
                .selectByInventoryIdAndSampleId(inventory.getId(), sample.getId());
        if (item == null) {
            throw exception(SAMPLE_INVENTORY_SAMPLE_NOT_IN);
        }
        if (Boolean.TRUE.equals(item.getScanned())) {
            throw exception(SAMPLE_INVENTORY_DUPLICATE_SCAN);
        }
        String actualLocation = StrUtil.trimToEmpty(req.getActualLocation());
        if (actualLocation.isEmpty()) {
            actualLocation = item.getExpectedLocation();
        } else if (!CODE_PATTERN.matcher(actualLocation).matches()) {
            throw exception(SAMPLE_LOCATION_INVALID);
        }
        String remark = trimRemark(req.getRemark());
        LocalDateTime now = LocalDateTime.now();
        SampleInventoryItemDO itemUpdate = new SampleInventoryItemDO();
        itemUpdate.setId(item.getId());
        itemUpdate.setScanned(true);
        itemUpdate.setActualLocation(actualLocation);
        itemUpdate.setScanOperatorId(operatorId != null ? operatorId : 0L);
        itemUpdate.setScanTime(now);
        itemUpdate.setRemark(remark);
        sampleInventoryItemMapper.updateById(itemUpdate);

        SampleFlowDO flow = SampleFlowDO.builder()
                .sampleId(sample.getId())
                .sampleCode(sample.getSampleCode())
                .action(SampleActionEnum.INVENTORY.getAction())
                .fromStatus(sample.getStatus())
                .toStatus(sample.getStatus())
                .operatorId(operatorId != null ? operatorId : 0L)
                .locationCode(actualLocation)
                .borrower("")
                .remark(StrUtil.isBlank(remark)
                        ? "盘点单 " + inventory.getInventoryNo()
                        : "盘点单 " + inventory.getInventoryNo() + "：" + remark)
                .build();
        sampleFlowMapper.insert(flow);

        SampleInventoryDO inventoryUpdate = new SampleInventoryDO();
        inventoryUpdate.setId(inventory.getId());
        inventoryUpdate.setScannedCount((inventory.getScannedCount() != null ? inventory.getScannedCount() : 0) + 1);
        sampleInventoryMapper.updateById(inventoryUpdate);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void complete(Long operatorId, SampleInventoryCompleteReqDTO req) {
        SampleInventoryDO inventory = validateOpenInventory(req.getInventoryId());
        List<SampleInventoryItemDO> items = sampleInventoryItemMapper.selectListByInventoryId(inventory.getId());
        int scannedCount = 0;
        int diffCount = 0;
        for (SampleInventoryItemDO item : items) {
            String diffType;
            if (!Boolean.TRUE.equals(item.getScanned())) {
                diffType = SampleDiffTypeEnum.MISSING.getType();
                diffCount++;
            } else {
                scannedCount++;
                String actual = StrUtil.nullToEmpty(item.getActualLocation());
                String expected = StrUtil.nullToEmpty(item.getExpectedLocation());
                if (!actual.equals(expected)) {
                    diffType = SampleDiffTypeEnum.LOCATION_DIFF.getType();
                    diffCount++;
                } else {
                    diffType = SampleDiffTypeEnum.NORMAL.getType();
                }
            }
            SampleInventoryItemDO itemUpdate = new SampleInventoryItemDO();
            itemUpdate.setId(item.getId());
            itemUpdate.setDiffType(diffType);
            sampleInventoryItemMapper.updateById(itemUpdate);
        }
        SampleInventoryDO inventoryUpdate = new SampleInventoryDO();
        inventoryUpdate.setId(inventory.getId());
        inventoryUpdate.setStatus(SampleInventoryStatusEnum.COMPLETED.getStatus());
        inventoryUpdate.setItemCount(items.size());
        inventoryUpdate.setScannedCount(scannedCount);
        inventoryUpdate.setDiffCount(diffCount);
        inventoryUpdate.setCompletedBy(operatorId != null ? operatorId : 0L);
        inventoryUpdate.setCompletedTime(LocalDateTime.now());
        sampleInventoryMapper.updateById(inventoryUpdate);
    }

    private SampleInventoryDO validateInventoryExists(Long id) {
        SampleInventoryDO inventory = sampleInventoryMapper.selectById(id);
        if (inventory == null) {
            throw exception(SAMPLE_INVENTORY_NOT_EXISTS);
        }
        return inventory;
    }

    private SampleInventoryDO validateOpenInventory(Long id) {
        SampleInventoryDO inventory = validateInventoryExists(id);
        if (!SampleInventoryStatusEnum.OPEN.getStatus().equals(inventory.getStatus())) {
            throw exception(SAMPLE_INVENTORY_CLOSED);
        }
        return inventory;
    }

    private SampleInventoryRespDTO buildInventoryResp(SampleInventoryDO inventory, boolean withItems) {
        SampleInventoryRespDTO dto = BeanUtils.toBean(inventory, SampleInventoryRespDTO.class);
        dto.setStatusName(SampleInventoryStatusEnum.nameOf(inventory.getStatus()));
        if (withItems) {
            List<SampleInventoryItemRespDTO> items = new ArrayList<>();
            for (SampleInventoryItemDO item : sampleInventoryItemMapper.selectListByInventoryId(inventory.getId())) {
                SampleInventoryItemRespDTO itemDto = BeanUtils.toBean(item, SampleInventoryItemRespDTO.class);
                itemDto.setExpectedStatusName(SampleStatusEnum.nameOf(item.getExpectedStatus()));
                itemDto.setDiffTypeName(diffTypeName(item.getDiffType()));
                items.add(itemDto);
            }
            dto.setItems(items);
        }
        return dto;
    }

    private String diffTypeName(String diffType) {
        if (StrUtil.isBlank(diffType)) {
            return "";
        }
        for (SampleDiffTypeEnum value : SampleDiffTypeEnum.values()) {
            if (value.getType().equals(diffType)) {
                return value.getName();
            }
        }
        return diffType;
    }

    private String nextInventoryNo() {
        return "INV-" + LocalDateTime.now().format(INVENTORY_NO_TIME) + "-"
                + UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase();
    }

    private String trimRemark(String remark) {
        String value = StrUtil.trimToEmpty(remark);
        if (value.length() > REMARK_MAX_LENGTH) {
            throw exception(SAMPLE_TRANSITION_INVALID);
        }
        return value;
    }

}
