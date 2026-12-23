package cn.iocoder.flymo.module.flymoo.service.style;

import cn.iocoder.flymo.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.flymo.module.flymoo.controller.admin.style.vo.StyleConfirmReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.style.vo.StyleRespDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.process.LaunchProcessDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.style.LaunchStyleDO;
import cn.iocoder.flymo.module.flymoo.dal.mysql.style.LaunchStyleMapper;
import cn.iocoder.flymo.module.flymoo.service.process.LaunchProcessService;
import jakarta.annotation.Resource;
import org.flowable.engine.TaskService;
import org.flowable.task.api.Task;
import org.flowable.task.api.TaskQuery;
import org.junit.jupiter.api.Test;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * {@link LaunchStyleServiceImpl} 的单元测试
 */
@Import(LaunchStyleServiceImpl.class)
public class LaunchStyleServiceImplTest extends BaseDbUnitTest {

    @Resource
    private LaunchStyleServiceImpl styleService;

    @Resource
    private LaunchStyleMapper styleMapper;

    @MockBean
    private LaunchProcessService processService;
    @MockBean
    private TaskService taskService;
    @MockBean
    private RedissonClient redissonClient;

    @Test
    public void testConfirmPersistsStableIdAndLogicalDeletion() {
        LaunchStyleDO style = LaunchStyleDO.builder()
                .processId(100L).styleNo("S001").styleName("连衣裙").color("红").sort(1).build();
        styleMapper.insert(style);
        mockActiveTask();

        StyleConfirmReqDTO req = new StyleConfirmReqDTO();
        req.setProcessId(100L);
        req.setTaskId("task-1");
        StyleConfirmReqDTO.StyleItemDTO item = new StyleConfirmReqDTO.StyleItemDTO();
        item.setStyleNo("S001");
        item.setStyleName("新款连衣裙");
        item.setColor("红");
        item.setSort(2);
        req.setStyles(List.of(item));

        List<StyleRespDTO> confirmed = styleService.confirm(req);
        styleService.confirm(req);

        assertEquals(1, styleService.listByProcessId(100L).size());
        assertEquals(style.getId(), confirmed.get(0).getId());
        assertEquals("新款连衣裙", styleMapper.selectById(style.getId()).getStyleName());

        StyleConfirmReqDTO.StyleItemDTO replacement = new StyleConfirmReqDTO.StyleItemDTO();
        replacement.setStyleNo("S002");
        replacement.setStyleName("外套");
        replacement.setColor(null);
        replacement.setSort(0);
        req.setStyles(List.of(replacement));
        styleService.confirm(req);

        assertEquals(1, styleService.listByProcessId(100L).size());
        assertEquals("S002", styleService.listByProcessId(100L).get(0).getStyleNo());
        assertEquals(true, styleMapper.selectListIncludingDeleted(100L).stream()
                .filter(row -> row.getId().equals(style.getId())).findFirst().orElseThrow().getDeleted());

        req.setStyles(List.of(item));
        styleService.confirm(req);
        assertEquals(style.getId(), styleService.listByProcessId(100L).get(0).getId());
        assertEquals(false, styleMapper.selectById(style.getId()).getDeleted());
    }

    private void mockActiveTask() {
        LaunchProcessDO process = new LaunchProcessDO();
        process.setProcessInstanceId("instance-1");
        when(processService.getProcess(100L)).thenReturn(process);
        RLock lock = mock(RLock.class);
        when(redissonClient.getLock(anyString())).thenReturn(lock);
        when(lock.tryLock()).thenReturn(true);
        when(lock.isHeldByCurrentThread()).thenReturn(true);
        TaskQuery query = mock(TaskQuery.class);
        Task task = mock(Task.class);
        when(taskService.createTaskQuery()).thenReturn(query);
        when(query.taskId("task-1")).thenReturn(query);
        when(query.active()).thenReturn(query);
        when(query.singleResult()).thenReturn(task);
        when(task.getProcessInstanceId()).thenReturn("instance-1");
        when(task.getFormKey()).thenReturn("STILL_PHOTO");
    }

    @Test
    public void testListByProcessId() {
        LaunchStyleDO style1 = LaunchStyleDO.builder()
                .processId(100L).styleNo("S001").styleName("连衣裙").color("红").sort(1).build();
        LaunchStyleDO style2 = LaunchStyleDO.builder()
                .processId(100L).styleNo("S002").styleName("半身裙").color("蓝").sort(2).build();
        LaunchStyleDO other = LaunchStyleDO.builder()
                .processId(200L).styleNo("S003").styleName("外套").color("黑").sort(1).build();
        styleMapper.insert(style1);
        styleMapper.insert(style2);
        styleMapper.insert(other);

        List<StyleRespDTO> styles = styleService.listByProcessId(100L);

        assertEquals(2, styles.size());
        assertEquals("S001", styles.get(0).getStyleNo());
        assertEquals("连衣裙", styles.get(0).getStyleName());
        assertEquals("红", styles.get(0).getColor());
        assertEquals(1, styles.get(0).getSort());
        assertEquals(100L, styles.get(0).getProcessId());
        assertEquals(style1.getId(), styles.get(0).getId());
    }

    @Test
    public void testListByProcessId_empty() {
        assertEquals(0, styleService.listByProcessId(999L).size());
    }

}