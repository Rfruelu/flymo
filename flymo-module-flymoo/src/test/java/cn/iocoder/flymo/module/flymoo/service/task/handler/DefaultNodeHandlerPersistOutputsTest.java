package cn.iocoder.flymo.module.flymoo.service.task.handler;

import cn.iocoder.flymo.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.CompleteTaskReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.NodeOutputItemDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.task.LaunchNodeOutputDO;
import cn.iocoder.flymo.module.flymoo.dal.mysql.task.LaunchNodeOutputMapper;
import cn.iocoder.flymo.module.flymoo.enums.NodeCodeConstants;
import jakarta.annotation.Resource;
import org.flowable.task.api.Task;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * {@link DefaultNodeHandler#persistOutputs} 的落库测试（H2）：同键覆盖、款式范围、输出编码隔离
 */
@Import(DefaultNodeHandler.class)
public class DefaultNodeHandlerPersistOutputsTest extends BaseDbUnitTest {

    @Resource
    private DefaultNodeHandler handler;

    @Resource
    private LaunchNodeOutputMapper nodeOutputMapper;

    private Task mockTask(String taskId) {
        Task task = mock(Task.class);
        when(task.getId()).thenReturn(taskId);
        when(task.getFormKey()).thenReturn(NodeCodeConstants.SAMPLE_DELIVERY);
        return task;
    }

    private NodeOutputItemDTO buildItem(Long styleId, String outputCode, Object content) {
        NodeOutputItemDTO item = new NodeOutputItemDTO();
        item.setStyleId(styleId);
        item.setOutputCode(outputCode);
        item.setDataType("ImageAsset[]");
        item.setContent(content);
        return item;
    }

    private CompleteTaskReqDTO buildReq(NodeOutputItemDTO... items) {
        CompleteTaskReqDTO req = new CompleteTaskReqDTO();
        req.setOutputs(List.of(items));
        return req;
    }

    @Test
    public void testPersistOutputs_sameKeyOverwrite() {
        handler.persistOutputs(100L, mockTask("task-1"),
                buildReq(buildItem(0L, "images", List.of(Map.of("url", "http://oss/a.png")))));
        handler.persistOutputs(100L, mockTask("task-2"),
                buildReq(buildItem(0L, "images",
                        List.of(Map.of("url", "http://oss/b.png"), Map.of("url", "http://oss/c.png")))));

        List<LaunchNodeOutputDO> outputs = nodeOutputMapper.selectListByProcessAndNode(
                100L, NodeCodeConstants.SAMPLE_DELIVERY);
        assertEquals(1, outputs.size());
        LaunchNodeOutputDO output = outputs.get(0);
        assertEquals("task-2", output.getTaskId());
        assertEquals("ImageAsset[]", output.getDataType());
        assertEquals(0L, output.getStyleId());
        assertEquals(2, ((List<?>) output.getContent()).size());
    }

    @Test
    public void testPersistOutputs_styleScope() {
        handler.persistOutputs(100L, mockTask("task-1"),
                buildReq(buildItem(null, "images", List.of()), buildItem(88L, "images", List.of())));

        assertNotNull(nodeOutputMapper.selectByUnique(100L, NodeCodeConstants.SAMPLE_DELIVERY, 0L, "images"));
        assertNotNull(nodeOutputMapper.selectByUnique(100L, NodeCodeConstants.SAMPLE_DELIVERY, 88L, "images"));
        assertEquals(2, nodeOutputMapper.selectListByProcessAndNode(
                100L, NodeCodeConstants.SAMPLE_DELIVERY).size());
    }

    @Test
    public void testPersistOutputs_differentOutputCode() {
        handler.persistOutputs(100L, mockTask("task-1"),
                buildReq(buildItem(0L, "images", List.of()), buildItem(0L, "videos", List.of())));

        assertEquals(2, nodeOutputMapper.selectListByProcessAndNode(
                100L, NodeCodeConstants.SAMPLE_DELIVERY).size());
    }

    @Test
    public void testPersistOutputs_nullOrEmpty() {
        assertDoesNotThrow(() -> handler.persistOutputs(100L, mockTask("task-1"), new CompleteTaskReqDTO()));
        CompleteTaskReqDTO empty = new CompleteTaskReqDTO();
        empty.setOutputs(List.of());
        assertDoesNotThrow(() -> handler.persistOutputs(100L, mockTask("task-1"), empty));

        assertEquals(0L, nodeOutputMapper.selectCount());
    }

}