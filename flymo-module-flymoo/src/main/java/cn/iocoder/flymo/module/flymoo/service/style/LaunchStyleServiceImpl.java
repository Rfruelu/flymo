package cn.iocoder.flymo.module.flymoo.service.style;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.flymo.framework.common.util.object.BeanUtils;
import cn.iocoder.flymo.module.flymoo.controller.admin.style.vo.StyleConfirmReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.style.vo.StyleRespDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.process.LaunchProcessDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.style.LaunchStyleDO;
import cn.iocoder.flymo.module.flymoo.dal.mysql.style.LaunchStyleMapper;
import cn.iocoder.flymo.module.flymoo.enums.NodeCodeConstants;
import cn.iocoder.flymo.module.flymoo.service.process.LaunchProcessService;
import jakarta.annotation.Resource;
import org.flowable.engine.TaskService;
import org.flowable.task.api.Task;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import static cn.iocoder.flymo.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.STYLE_CONFIRM_NODE_INVALID;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.STYLE_DUPLICATE;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.TASK_PROCESSING;

/**
 * 上新款式 Service 实现类
 */
@Service
@Validated
public class LaunchStyleServiceImpl implements LaunchStyleService {

    @Resource
    private LaunchStyleMapper styleMapper;
    @Resource
    private LaunchProcessService processService;
    @Resource
    private TaskService taskService;
    @Resource
    private RedissonClient redissonClient;

    @Override
    public List<StyleRespDTO> listByProcessId(Long processId) {
        return BeanUtils.toBean(styleMapper.selectListByProcessId(processId), StyleRespDTO.class);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public List<StyleRespDTO> confirm(StyleConfirmReqDTO req) {
        RLock lock = redissonClient.getLock("flymoo:style:confirm:" + req.getTaskId());
        if (!lock.tryLock()) {
            throw exception(TASK_PROCESSING);
        }
        try {
            validateTask(req);
            Set<String> submittedKeys = new HashSet<>();
            for (StyleConfirmReqDTO.StyleItemDTO item : req.getStyles()) {
                if (!submittedKeys.add(naturalKey(item.getStyleNo(), item.getColor()))) {
                    throw exception(STYLE_DUPLICATE);
                }
            }
            Map<String, LaunchStyleDO> existing = styleMapper.selectListIncludingDeleted(req.getProcessId()).stream()
                    .collect(Collectors.toMap(row -> naturalKey(row.getStyleNo(), row.getColor()), Function.identity()));
            List<LaunchStyleDO> activeRows = existing.values().stream()
                    .filter(row -> Boolean.FALSE.equals(row.getDeleted())).toList();
            Set<String> retainedKeys = new HashSet<>();
            for (StyleConfirmReqDTO.StyleItemDTO item : req.getStyles()) {
                String key = naturalKey(item.getStyleNo(), item.getColor());
                if (!retainedKeys.add(key)) {
                    throw exception(STYLE_DUPLICATE);
                }
                LaunchStyleDO row = existing.get(key);
                boolean newRow = row == null;
                boolean wasDeleted = !newRow && Boolean.TRUE.equals(row.getDeleted());
                if (newRow) {
                    row = LaunchStyleDO.builder().processId(req.getProcessId()).build();
                }
                row.setStyleNo(item.getStyleNo());
                row.setStyleName(StrUtil.nullToEmpty(item.getStyleName()));
                row.setColor(StrUtil.nullToEmpty(item.getColor()));
                row.setSort(item.getSort() != null ? item.getSort() : 0);
                row.setDeleted(false);
                if (newRow) {
                    styleMapper.insert(row);
                } else {
                    if (wasDeleted) {
                        styleMapper.restore(row.getId());
                    }
                    styleMapper.updateById(row);
                }
            }
            for (LaunchStyleDO row : activeRows) {
                if (!retainedKeys.contains(naturalKey(row.getStyleNo(), row.getColor()))) {
                    row.setDeleted(true);
                    styleMapper.markDeleted(row.getId());
                    styleMapper.updateById(row);
                }
            }
            return listByProcessId(req.getProcessId());
        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    private void validateTask(StyleConfirmReqDTO req) {
        LaunchProcessDO process = processService.getProcess(req.getProcessId());
        Task task = taskService.createTaskQuery().taskId(req.getTaskId()).active().singleResult();
        if (task == null || !NodeCodeConstants.STILL_PHOTO.equals(task.getFormKey())
                || !process.getProcessInstanceId().equals(task.getProcessInstanceId())) {
            throw exception(STYLE_CONFIRM_NODE_INVALID);
        }
    }

    private String naturalKey(String styleNo, String color) {
        return StrUtil.nullToEmpty(styleNo) + "\u0000" + StrUtil.nullToEmpty(color);
    }
}
