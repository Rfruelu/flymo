package cn.iocoder.flymo.module.flymoo.service.style;

import cn.iocoder.flymo.framework.common.exception.ServiceException;
import cn.iocoder.flymo.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.flymo.module.flymoo.controller.admin.style.vo.StyleConfirmReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.style.vo.StyleRespDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.process.LaunchProcessDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.style.LaunchStyleDO;
import cn.iocoder.flymo.module.flymoo.dal.mysql.style.LaunchStyleMapper;
import cn.iocoder.flymo.module.flymoo.service.process.LaunchProcessService;
import org.flowable.engine.TaskService;
import org.flowable.task.api.Task;
import org.flowable.task.api.TaskQuery;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;

import java.util.List;

import static cn.iocoder.flymo.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class LaunchStyleConfirmServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private LaunchStyleServiceImpl styleService;
    @Mock
    private LaunchStyleMapper styleMapper;
    @Mock
    private LaunchProcessService processService;
    @Mock
    private TaskService taskService;
    @Mock
    private RedissonClient redissonClient;
    @Mock
    private RLock lock;
    @Mock
    private TaskQuery taskQuery;
    @Mock
    private Task task;

    @Test
    void confirmUpdatesStableRowsAndLogicallyDeletesOmittedStyles() {
        mockActiveTask();
        LaunchStyleDO retained = style(1L, "S001", "旧名", "红", 1);
        LaunchStyleDO removed = style(2L, "S002", "外套", "黑", 2);
        when(styleMapper.selectListIncludingDeleted(100L)).thenReturn(List.of(retained, removed));
        when(styleMapper.selectListByProcessId(100L)).thenReturn(List.of(retained));
        StyleConfirmReqDTO req = request("S001", "红");

        List<StyleRespDTO> result = styleService.confirm(req);

        assertEquals(1, result.get(0).getId());
        verify(styleMapper).updateById(argThat((LaunchStyleDO row) -> row.getId().equals(1L)
                && "连衣裙".equals(row.getStyleName()) && Boolean.FALSE.equals(row.getDeleted())));
        verify(styleMapper).updateById(argThat((LaunchStyleDO row) -> row.getId().equals(2L) && Boolean.TRUE.equals(row.getDeleted())));
        verify(styleMapper, never()).insert(any(LaunchStyleDO.class));
    }

    @Test
    void confirmRestoresDeletedNaturalKeyWithoutChangingId() {
        mockActiveTask();
        LaunchStyleDO deleted = style(9L, "S001", "旧名", "红", 1);
        deleted.setDeleted(true);
        when(styleMapper.selectListIncludingDeleted(100L)).thenReturn(List.of(deleted));
        when(styleMapper.selectListByProcessId(100L)).thenReturn(List.of(deleted));

        styleService.confirm(request("S001", "红"));

        verify(styleMapper).updateById(argThat((LaunchStyleDO row) -> row.getId().equals(9L)
                && Boolean.FALSE.equals(row.getDeleted()) && "连衣裙".equals(row.getStyleName())));
        verify(styleMapper, never()).insert(any(LaunchStyleDO.class));
    }

    @Test
    void confirmInsertsNewStyleAndIsIdempotent() {
        mockActiveTask();
        when(styleMapper.selectListIncludingDeleted(100L)).thenReturn(List.of(), List.of(style(3L, "S001", "连衣裙", "红", 1)));
        when(styleMapper.selectListByProcessId(100L)).thenReturn(List.of(style(3L, "S001", "连衣裙", "红", 1)));

        assertDoesNotThrow(() -> styleService.confirm(request("S001", "红")));
        assertDoesNotThrow(() -> styleService.confirm(request("S001", "红")));

        verify(styleMapper, times(1)).insert(any(LaunchStyleDO.class));
    }

    @Test
    void confirmRejectsWrongNode() {
        when(redissonClient.getLock(anyString())).thenReturn(lock);
        when(lock.tryLock()).thenReturn(true);
        when(taskService.createTaskQuery()).thenReturn(taskQuery);
        when(taskQuery.taskId("task-1")).thenReturn(taskQuery);
        when(taskQuery.active()).thenReturn(taskQuery);
        when(taskQuery.singleResult()).thenReturn(task);
        when(task.getFormKey()).thenReturn("COPY_OUTPUT");

        assertServiceException(() -> styleService.confirm(request("S001", "红")), STYLE_CONFIRM_NODE_INVALID);
        verifyNoInteractions(styleMapper);
    }

    @Test
    void confirmRejectsTaskFromAnotherProcess() {
        mockActiveTask();
        LaunchProcessDO process = new LaunchProcessDO();
        process.setProcessInstanceId("other-instance");
        when(processService.getProcess(100L)).thenReturn(process);

        assertServiceException(() -> styleService.confirm(request("S001", "红")), STYLE_CONFIRM_NODE_INVALID);
        verifyNoInteractions(styleMapper);
    }

    @Test
    void confirmRejectsDuplicateNaturalKeys() {
        mockActiveTask();
        StyleConfirmReqDTO req = request("S001", "红");
        req.setStyles(new java.util.ArrayList<>(List.of(req.getStyles().get(0), req.getStyles().get(0))));

        assertServiceException(() -> styleService.confirm(req), STYLE_DUPLICATE);
        verify(styleMapper, never()).insert(any(LaunchStyleDO.class));
    }

    @Test
    void confirmRejectsConcurrentSubmission() {
        when(redissonClient.getLock(anyString())).thenReturn(lock);
        when(lock.tryLock()).thenReturn(false);

        assertServiceException(() -> styleService.confirm(request("S001", "红")), TASK_PROCESSING);
        verifyNoInteractions(taskService, styleMapper);
        verify(lock, never()).unlock();
    }

    private void mockActiveTask() {
        LaunchProcessDO process = new LaunchProcessDO();
        process.setProcessInstanceId("instance-1");
        when(processService.getProcess(100L)).thenReturn(process);
        when(redissonClient.getLock(anyString())).thenReturn(lock);
        when(lock.tryLock()).thenReturn(true);
        when(taskService.createTaskQuery()).thenReturn(taskQuery);
        when(taskQuery.taskId("task-1")).thenReturn(taskQuery);
        when(taskQuery.active()).thenReturn(taskQuery);
        when(taskQuery.singleResult()).thenReturn(task);
        when(task.getProcessInstanceId()).thenReturn("instance-1");
        when(task.getFormKey()).thenReturn("STILL_PHOTO");
    }

    private StyleConfirmReqDTO request(String styleNo, String color) {
        StyleConfirmReqDTO req = new StyleConfirmReqDTO();
        req.setProcessId(100L);
        req.setTaskId("task-1");
        StyleConfirmReqDTO.StyleItemDTO item = new StyleConfirmReqDTO.StyleItemDTO();
        item.setStyleNo(styleNo);
        item.setStyleName("连衣裙");
        item.setColor(color);
        item.setSort(1);
        req.setStyles(List.of(item));
        return req;
    }

    private LaunchStyleDO style(Long id, String styleNo, String styleName, String color, Integer sort) {
        LaunchStyleDO result = LaunchStyleDO.builder().id(id).processId(100L).styleNo(styleNo).styleName(styleName)
                .color(color).sort(sort).build();
        result.setDeleted(false);
        return result;
    }
}
