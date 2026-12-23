package cn.iocoder.flymo.module.flymoo.service.nodeoutput;

import cn.iocoder.flymo.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.flymo.module.flymoo.controller.admin.nodeoutput.vo.ImageAssetDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.nodeoutput.vo.NodeOutputResolveReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.nodeoutput.vo.NodeOutputResolveRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.nodeoutput.vo.VideoAssetDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationTaskDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.task.LaunchNodeOutputDO;
import cn.iocoder.flymo.module.flymoo.dal.mysql.task.LaunchNodeOutputMapper;
import cn.iocoder.flymo.module.flymoo.enums.NodeCodeConstants;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static cn.iocoder.flymo.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.NODE_OUTPUT_NOT_EXISTS;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.OUTPUT_TYPE_MISMATCH;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link LaunchNodeOutputServiceImpl} 的单元测试（H2）：数据引用解析
 *
 * <p>覆盖命中/不存在、款式范围 ALL→style_id=0 与指定款式、声明类型比对。</p>
 */
@Import(LaunchNodeOutputServiceImpl.class)
public class LaunchNodeOutputServiceImplTest extends BaseDbUnitTest {

    private static final Long PROCESS_ID = 100L;
    private static final String OUTPUT_CODE = "images";
    private static final String DATA_TYPE = "ImageAsset[]";

    @Resource
    private LaunchNodeOutputServiceImpl nodeOutputService;

    @Resource
    private LaunchNodeOutputMapper nodeOutputMapper;

    private void insertOutput(Long styleId, String dataType, Object content) {
        insertOutput(NodeCodeConstants.STYLING_PLAN_OUTPUT, styleId, OUTPUT_CODE, dataType, content);
    }

    private void insertOutput(String nodeCode, Long styleId, String outputCode, String dataType, Object content) {
        nodeOutputMapper.insert(LaunchNodeOutputDO.builder()
                .processId(PROCESS_ID)
                .nodeCode(nodeCode)
                .styleId(styleId)
                .outputCode(outputCode)
                .dataType(dataType)
                .content(content)
                .taskId("task-1")
                .build());
    }

    private List<Map<String, Object>> images(String url) {
        return List.of(Map.of("materialId", 11, "url", url, "name", "a.png"));
    }

    private NodeOutputResolveReqDTO buildReq() {
        NodeOutputResolveReqDTO req = new NodeOutputResolveReqDTO();
        req.setProcessId(PROCESS_ID);
        req.setSourceNodeCode(NodeCodeConstants.STYLING_PLAN_OUTPUT);
        req.setOutputCode(OUTPUT_CODE);
        return req;
    }

    @Test
    public void testResolve_hitReturnsDataTypeAndContent() {
        insertOutput(0L, DATA_TYPE, images("http://oss/a.png"));

        NodeOutputResolveRespDTO resp = nodeOutputService.resolve(buildReq());

        assertEquals(DATA_TYPE, resp.getDataType());
        assertEquals(NodeCodeConstants.STYLING_PLAN_OUTPUT, resp.getSourceNodeCode());
        assertEquals(OUTPUT_CODE, resp.getOutputCode());
        List<?> content = (List<?>) resp.getContent();
        assertEquals(1, content.size());
        assertEquals("http://oss/a.png", ((Map<?, ?>) content.get(0)).get("url"));
    }

    @Test
    public void testResolve_missingThrowsNodeOutputNotExists() {
        assertServiceException(() -> nodeOutputService.resolve(buildReq()), NODE_OUTPUT_NOT_EXISTS);

        // 同流程同节点但输出编码不同：同样视为不存在
        insertOutput(NodeCodeConstants.STYLING_PLAN_OUTPUT, 0L, "videos", DATA_TYPE, images("http://oss/a.png"));
        assertServiceException(() -> nodeOutputService.resolve(buildReq()), NODE_OUTPUT_NOT_EXISTS);
    }

    @Test
    public void testResolve_styleScopeAllUsesStyleIdZero() {
        insertOutput(0L, DATA_TYPE, images("http://oss/all.png"));
        insertOutput(88L, DATA_TYPE, images("http://oss/style-88.png"));

        NodeOutputResolveReqDTO req = buildReq();
        req.setStyleScope("ALL");
        req.setStyleId(88L); // ALL 时忽略指定款式

        List<?> content = (List<?>) nodeOutputService.resolve(req).getContent();
        assertEquals("http://oss/all.png", ((Map<?, ?>) content.get(0)).get("url"));
    }

    @Test
    public void testResolve_specifiedStyleIdResolvesThatRow() {
        insertOutput(0L, DATA_TYPE, images("http://oss/all.png"));
        insertOutput(88L, DATA_TYPE, images("http://oss/style-88.png"));

        NodeOutputResolveReqDTO req = buildReq();
        req.setStyleScope("STYLE");
        req.setStyleId(88L);

        List<?> content = (List<?>) nodeOutputService.resolve(req).getContent();
        assertEquals("http://oss/style-88.png", ((Map<?, ?>) content.get(0)).get("url"));

        // 指定款式无输出行：不回落到流程级
        req.setStyleId(99L);
        assertServiceException(() -> nodeOutputService.resolve(req), NODE_OUTPUT_NOT_EXISTS);
    }

    @Test
    public void testResolve_expectedDataTypeMismatchThrows() {
        insertOutput(0L, DATA_TYPE, images("http://oss/a.png"));

        NodeOutputResolveReqDTO req = buildReq();
        req.setExpectedDataType("String");

        assertServiceException(() -> nodeOutputService.resolve(req), OUTPUT_TYPE_MISMATCH);
    }

    @Test
    public void testResolve_expectedDataTypeMatchOk() {
        insertOutput(0L, DATA_TYPE, images("http://oss/a.png"));

        NodeOutputResolveReqDTO req = buildReq();
        req.setExpectedDataType(DATA_TYPE);

        assertEquals(DATA_TYPE, nodeOutputService.resolve(req).getDataType());
    }

    @Test
    public void testResolve_blankStyleScopeDefaultsToAll() {
        insertOutput(0L, DATA_TYPE, images("http://oss/all.png"));
        insertOutput(88L, DATA_TYPE, images("http://oss/style-88.png"));

        NodeOutputResolveReqDTO req = buildReq();
        req.setStyleScope(null);
        req.setStyleId(88L);
        assertEquals("http://oss/all.png",
                ((Map<?, ?>) ((List<?>) nodeOutputService.resolve(req).getContent()).get(0)).get("url"));

        req.setStyleScope("");
        assertEquals("http://oss/all.png",
                ((Map<?, ?>) ((List<?>) nodeOutputService.resolve(req).getContent()).get(0)).get("url"));
    }

    // ========== upsertAiOutput ==========

    private AiGenerationTaskDO aiTask(Long styleId) {
        return AiGenerationTaskDO.builder().id(500L).processId(PROCESS_ID)
                .nodeCode("IMAGE_GENERATION").styleId(styleId).build();
    }

    private List<ImageAssetDTO> assets(String url, String resolution) {
        ImageAssetDTO asset = new ImageAssetDTO();
        asset.setMaterialId(11L);
        asset.setUrl(url);
        asset.setName("a.png");
        asset.setResolution(resolution);
        return List.of(asset);
    }

    @Test
    public void testUpsertAiOutput_insertsImageAssetArray() {
        nodeOutputService.upsertAiOutput(aiTask(7L), assets("http://oss/a.png", "768x1024"));

        LaunchNodeOutputDO output = nodeOutputMapper.selectByUnique(PROCESS_ID, "IMAGE_GENERATION", 7L, "model");
        assertNotNull(output);
        assertEquals(DATA_TYPE, output.getDataType());
        assertEquals("500", output.getTaskId());
        List<?> content = (List<?>) output.getContent();
        assertEquals(1, content.size());
        Map<?, ?> asset = (Map<?, ?>) content.get(0);
        assertEquals(11, ((Number) asset.get("materialId")).intValue());
        assertEquals("http://oss/a.png", asset.get("url"));
        assertEquals("768x1024", asset.get("resolution"));
        assertEquals("a.png", asset.get("name"));
    }

    @Test
    public void testUpsertAiOutput_overwritesSameKey() {
        nodeOutputService.upsertAiOutput(aiTask(7L), assets("http://oss/old.png", "64x64"));
        AiGenerationTaskDO second = aiTask(7L);
        second.setId(501L);

        nodeOutputService.upsertAiOutput(second, assets("http://oss/new.png", "128x128"));

        assertEquals(1L, nodeOutputMapper.selectCount());
        LaunchNodeOutputDO output = nodeOutputMapper.selectByUnique(PROCESS_ID, "IMAGE_GENERATION", 7L, "model");
        assertEquals("501", output.getTaskId());
        assertEquals("http://oss/new.png", ((Map<?, ?>) ((List<?>) output.getContent()).get(0)).get("url"));
    }

    @Test
    public void testUpsertAiOutput_nullStyleIdFallsBackToProcessLevel() {
        nodeOutputService.upsertAiOutput(aiTask(null), assets("http://oss/a.png", "64x64"));

        assertNotNull(nodeOutputMapper.selectByUnique(PROCESS_ID, "IMAGE_GENERATION", 0L, "model"));
    }

    // ========== 计划项输出聚合（027） ==========

    @Test
    public void testUpsertAiOutput_planTask_mergesOtherPlanItemsAndReplacesSameItem() {
        AiGenerationTaskDO taskA = aiTask(7L);
        taskA.setId(500L);
        taskA.setPlanId(900L);
        taskA.setPlanItemId(901L);
        ImageAssetDTO a1 = new ImageAssetDTO();
        a1.setMaterialId(11L);
        a1.setUrl("http://oss/a1.png");
        a1.setName("a1.png");
        a1.setPlanItemId(901L);
        nodeOutputService.upsertAiOutput(taskA, List.of(a1));

        AiGenerationTaskDO taskB = aiTask(7L);
        taskB.setId(501L);
        taskB.setPlanId(900L);
        taskB.setPlanItemId(902L);
        ImageAssetDTO b1 = new ImageAssetDTO();
        b1.setMaterialId(21L);
        b1.setUrl("http://oss/b1.png");
        b1.setName("b1.png");
        b1.setPlanItemId(902L);
        nodeOutputService.upsertAiOutput(taskB, List.of(b1));

        LaunchNodeOutputDO merged = nodeOutputMapper.selectByUnique(PROCESS_ID, "IMAGE_GENERATION", 7L, "model");
        List<?> content = (List<?>) merged.getContent();
        assertEquals(2, content.size());
        assertEquals("http://oss/a1.png", ((Map<?, ?>) content.get(0)).get("url"));
        assertEquals("http://oss/b1.png", ((Map<?, ?>) content.get(1)).get("url"));

        // 重跑条目 A（新任务、同 planItemId）：仅替换 A 的旧资产，保留 B
        AiGenerationTaskDO rerunA = aiTask(7L);
        rerunA.setId(502L);
        rerunA.setPlanId(900L);
        rerunA.setPlanItemId(901L);
        ImageAssetDTO a2 = new ImageAssetDTO();
        a2.setMaterialId(12L);
        a2.setUrl("http://oss/a2.png");
        a2.setName("a2.png");
        a2.setPlanItemId(901L);
        ImageAssetDTO a3 = new ImageAssetDTO();
        a3.setMaterialId(13L);
        a3.setUrl("http://oss/a3.png");
        a3.setName("a3.png");
        a3.setPlanItemId(901L);
        nodeOutputService.upsertAiOutput(rerunA, List.of(a2, a3));

        LaunchNodeOutputDO rerun = nodeOutputMapper.selectByUnique(PROCESS_ID, "IMAGE_GENERATION", 7L, "model");
        List<?> rerunContent = (List<?>) rerun.getContent();
        assertEquals(3, rerunContent.size());
        assertEquals("http://oss/b1.png", ((Map<?, ?>) rerunContent.get(0)).get("url"));
        assertEquals("http://oss/a2.png", ((Map<?, ?>) rerunContent.get(1)).get("url"));
        assertEquals("http://oss/a3.png", ((Map<?, ?>) rerunContent.get(2)).get("url"));
        assertEquals("502", rerun.getTaskId());
    }

    @Test
    public void testUpsertAiOutput_concurrentPlanItems_mergeWithoutLoss() throws Exception {
        int itemCount = 8;
        ExecutorService pool = Executors.newFixedThreadPool(itemCount);
        CountDownLatch ready = new CountDownLatch(itemCount);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<?>> futures = new ArrayList<>();
        try {
            for (int i = 0; i < itemCount; i++) {
                long planItemId = 901L + i;
                int seq = i;
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    start.await(5, TimeUnit.SECONDS);
                    upsertPlanItem(seq, planItemId);
                    return null;
                }));
            }
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            for (Future<?> future : futures) {
                future.get(20, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }
        LaunchNodeOutputDO output = nodeOutputMapper.selectByUnique(PROCESS_ID, "IMAGE_GENERATION", 7L, "model");
        assertNotNull(output);
        List<?> content = (List<?>) output.getContent();
        assertEquals(itemCount, content.size());
        Set<Long> ids = content.stream().map(item -> ((Number) ((Map<?, ?>) item).get("planItemId")).longValue())
                .collect(Collectors.toSet());
        assertEquals(Set.of(901L, 902L, 903L, 904L, 905L, 906L, 907L, 908L), ids);
    }

    private void upsertPlanItem(int seq, long planItemId) {
        AiGenerationTaskDO task = aiTask(7L);
        task.setId(500L + seq);
        task.setPlanId(900L);
        task.setPlanItemId(planItemId);
        ImageAssetDTO asset = new ImageAssetDTO();
        asset.setMaterialId(1000L + seq);
        asset.setUrl("http://oss/plan-" + seq + ".png");
        asset.setName("plan-" + seq + ".png");
        asset.setPlanItemId(planItemId);
        nodeOutputService.upsertAiOutput(task, List.of(asset));
    }

    @Test
    public void testUpsertAiVideoOutput_planTask_mergesByPlanItemId() {
        AiGenerationTaskDO taskA = aiTask(7L);
        taskA.setId(600L);
        taskA.setPlanId(900L);
        taskA.setPlanItemId(911L);
        VideoAssetDTO va = new VideoAssetDTO();
        va.setMaterialId(31L);
        va.setUrl("http://oss/v1.mp4");
        va.setPlanItemId(911L);
        nodeOutputService.upsertAiVideoOutput(taskA, List.of(va));

        AiGenerationTaskDO taskB = aiTask(7L);
        taskB.setId(601L);
        taskB.setPlanId(900L);
        taskB.setPlanItemId(912L);
        VideoAssetDTO vb = new VideoAssetDTO();
        vb.setMaterialId(32L);
        vb.setUrl("http://oss/v2.mp4");
        vb.setPlanItemId(912L);
        nodeOutputService.upsertAiVideoOutput(taskB, List.of(vb));

        LaunchNodeOutputDO output = nodeOutputMapper.selectByUnique(PROCESS_ID, "IMAGE_GENERATION", 7L, "videos");
        assertNotNull(output);
        assertEquals("VideoAsset[]", output.getDataType());
        List<?> content = (List<?>) output.getContent();
        assertEquals(2, content.size());
        assertEquals(911L, ((Number) ((Map<?, ?>) content.get(0)).get("planItemId")).longValue());
        assertEquals(912L, ((Number) ((Map<?, ?>) content.get(1)).get("planItemId")).longValue());
    }

    @Test
    public void testUpsertAiOutput_resolvableByDownstreamReference() {
        nodeOutputService.upsertAiOutput(aiTask(0L), assets("http://oss/a.png", "1024x1024"));

        NodeOutputResolveReqDTO req = new NodeOutputResolveReqDTO();
        req.setProcessId(PROCESS_ID);
        req.setSourceNodeCode("IMAGE_GENERATION");
        req.setOutputCode("model");
        req.setExpectedDataType(DATA_TYPE);

        NodeOutputResolveRespDTO resp = nodeOutputService.resolve(req);

        assertEquals(DATA_TYPE, resp.getDataType());
        assertEquals("http://oss/a.png", ((Map<?, ?>) ((List<?>) resp.getContent()).get(0)).get("url"));
    }

    @Test
    public void testUpsertAiOutput_mapsEachImageNodeToFormOutputCodeAndResolves() {
        String[][] mappings = {
                {"IMAGE_GENERATION", "model"},
                {"STILL_IMAGE_COLOR_CORRECTION", "colorCorrected"},
                {"STILL_PHOTO_RESHOOT", "reshoot"},
                {"IMAGE_GENERATION_AFTER_L1", "action"}
        };
        for (String[] mapping : mappings) {
            AiGenerationTaskDO task = aiTask(0L);
            task.setNodeCode(mapping[0]);
            nodeOutputService.upsertAiOutput(task, assets("http://oss/" + mapping[1] + ".png", "64x64"));

            NodeOutputResolveReqDTO req = new NodeOutputResolveReqDTO();
            req.setProcessId(PROCESS_ID);
            req.setSourceNodeCode(mapping[0]);
            req.setOutputCode(mapping[1]);
            req.setExpectedDataType(DATA_TYPE);

            NodeOutputResolveRespDTO resp = nodeOutputService.resolve(req);
            assertEquals(DATA_TYPE, resp.getDataType());
            assertEquals("http://oss/" + mapping[1] + ".png",
                    ((Map<?, ?>) ((List<?>) resp.getContent()).get(0)).get("url"));
        }
    }

}