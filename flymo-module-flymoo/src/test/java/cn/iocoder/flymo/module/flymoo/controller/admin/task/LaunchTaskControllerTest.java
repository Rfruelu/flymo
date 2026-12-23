package cn.iocoder.flymo.module.flymoo.controller.admin.task;

import cn.iocoder.flymo.framework.common.pojo.CommonResult;
import cn.iocoder.flymo.framework.common.pojo.PageResult;
import cn.iocoder.flymo.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.CompleteTaskReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.LaunchTaskDetailRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.LaunchTaskPageReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.LaunchTaskRespDTO;
import cn.iocoder.flymo.module.flymoo.service.task.LaunchTaskService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

/**
 * {@link LaunchTaskController} 的单元测试
 */
@ExtendWith(MockitoExtension.class)
public class LaunchTaskControllerTest {

    @InjectMocks
    private LaunchTaskController controller;

    @Mock
    private LaunchTaskService taskService;

    @Test
    public void testGetTaskPage() {
        LaunchTaskPageReqDTO req = new LaunchTaskPageReqDTO();
        LaunchTaskRespDTO task = new LaunchTaskRespDTO();
        task.setTaskId("task-1");
        when(taskService.getTaskPage(1L, req)).thenReturn(new PageResult<>(List.of(task), 1L));

        try (MockedStatic<SecurityFrameworkUtils> mocked = mockStatic(SecurityFrameworkUtils.class)) {
            mocked.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(1L);
            CommonResult<PageResult<LaunchTaskRespDTO>> result = controller.getTaskPage(req);
            assertEquals(0, result.getCode());
            assertEquals("task-1", result.getData().getList().get(0).getTaskId());
        }
    }

    @Test
    public void testGetTaskDetail() {
        LaunchTaskDetailRespDTO detail = new LaunchTaskDetailRespDTO();
        detail.setTaskId("task-1");
        when(taskService.getTaskDetail(1L, "task-1")).thenReturn(detail);

        try (MockedStatic<SecurityFrameworkUtils> mocked = mockStatic(SecurityFrameworkUtils.class)) {
            mocked.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(1L);
            CommonResult<LaunchTaskDetailRespDTO> result = controller.getTaskDetail("task-1");
            assertEquals(0, result.getCode());
            assertEquals("task-1", result.getData().getTaskId());
        }
    }

    @Test
    public void testCompleteTask() {
        CompleteTaskReqDTO req = new CompleteTaskReqDTO();
        req.setTaskId("task-1");

        try (MockedStatic<SecurityFrameworkUtils> mocked = mockStatic(SecurityFrameworkUtils.class)) {
            mocked.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(1L);
            CommonResult<Boolean> result = controller.completeTask(req);
            assertEquals(0, result.getCode());
            assertEquals(true, result.getData());
        }
        verify(taskService).completeTask(1L, req);
    }

}