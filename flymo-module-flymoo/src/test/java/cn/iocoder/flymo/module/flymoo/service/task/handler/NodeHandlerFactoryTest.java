package cn.iocoder.flymo.module.flymoo.service.task.handler;

import cn.iocoder.flymo.module.flymoo.controller.admin.task.vo.CompleteTaskReqDTO;
import cn.iocoder.flymo.module.flymoo.enums.NodeCodeConstants;
import org.flowable.task.api.Task;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * {@link NodeHandlerFactory} 的单元测试
 */
public class NodeHandlerFactoryTest {

    private final DefaultNodeHandler defaultHandler = new DefaultNodeHandler();

    private final NodeHandler stylingPlanReviewHandler = new NodeHandler() {

        @Override
        public Set<String> supportedNodeCodes() {
            return Set.of(NodeCodeConstants.STYLING_PLAN_REVIEW);
        }

        @Override
        public List<String> allowedDecisions(Task task) {
            return List.of();
        }

        @Override
        public void validate(Long userId, Task task, CompleteTaskReqDTO req) {
        }

        @Override
        public void persistOutputs(Long processId, Task task, CompleteTaskReqDTO req) {
        }

        @Override
        public NodeVariables buildVariables(Long userId, Task task, CompleteTaskReqDTO req) {
            return new NodeVariables();
        }
    };

    private NodeHandlerFactory factory;

    @BeforeEach
    public void setUp() {
        factory = new NodeHandlerFactory(List.of(stylingPlanReviewHandler, defaultHandler));
        ReflectionTestUtils.setField(factory, "defaultHandler", defaultHandler);
    }

    @Test
    public void testGet_specialNode() {
        assertSame(stylingPlanReviewHandler, factory.get(NodeCodeConstants.STYLING_PLAN_REVIEW));
    }

    @Test
    public void testGet_defaultNode() {
        assertSame(defaultHandler, factory.get(NodeCodeConstants.SAMPLE_DELIVERY));
    }

    @Test
    public void testGet_unknownNode() {
        assertSame(defaultHandler, factory.get("UNKNOWN_NODE"));
    }

    @Test
    public void testGet_subclassOfDefaultHandler_routedBySupportedNodeCodes() {
        DefaultNodeHandler aiHandler = new DefaultNodeHandler() {
            @Override
            public Set<String> supportedNodeCodes() {
                return Set.of(NodeCodeConstants.IMAGE_GENERATION);
            }
        };
        NodeHandlerFactory withSubclass = new NodeHandlerFactory(
                List.of(aiHandler, defaultHandler));
        ReflectionTestUtils.setField(withSubclass, "defaultHandler", defaultHandler);

        assertSame(aiHandler, withSubclass.get(NodeCodeConstants.IMAGE_GENERATION));
        assertSame(defaultHandler, withSubclass.get(NodeCodeConstants.SAMPLE_DELIVERY));
    }

}