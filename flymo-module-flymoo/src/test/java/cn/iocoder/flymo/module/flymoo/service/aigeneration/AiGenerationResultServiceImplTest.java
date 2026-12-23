package cn.iocoder.flymo.module.flymoo.service.aigeneration;

import cn.hutool.http.HttpUtil;
import cn.iocoder.flymo.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenParamsDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationCandidateDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationTaskDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.material.MaterialCategoryDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.material.MaterialDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.task.LaunchNodeOutputDO;
import cn.iocoder.flymo.module.flymoo.dal.mysql.aigeneration.AiGenerationCandidateMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.aigeneration.AiGenerationTaskMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.material.MaterialCategoryMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.material.MaterialMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.task.LaunchNodeOutputMapper;
import cn.iocoder.flymo.module.flymoo.enums.AiCandidateSelectStatusEnum;
import cn.iocoder.flymo.module.flymoo.enums.AiCandidateSourceEnum;
import cn.iocoder.flymo.module.flymoo.enums.AiGenTypeEnum;
import cn.iocoder.flymo.module.flymoo.enums.AiGenerationStatusEnum;
import cn.iocoder.flymo.module.flymoo.enums.MaterialSourceEnum;
import cn.iocoder.flymo.module.flymoo.enums.MaterialTypeEnum;
import cn.iocoder.flymo.module.flymoo.service.material.MaterialServiceImpl;
import cn.iocoder.flymo.module.flymoo.service.nodeoutput.LaunchNodeOutputServiceImpl;
import cn.iocoder.flymo.module.infra.api.file.FileApi;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.redisson.api.RedissonClient;
import org.mockito.MockedStatic;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.transaction.TransactionAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static cn.iocoder.flymo.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.AI_TASK_STATUS_INVALID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * {@link AiGenerationResultServiceImpl} 的单元测试（H2 + mock 文件服务/下载）
 *
 * <p>覆盖：转存素材 source=2 + 实际像素分辨率、节点输出 ImageAsset[] 回写、
 * 迟到结果丢弃、下载重试、状态竞态整体回滚、失败原因脱敏。</p>
 */
@Import({AiGenerationResultServiceImpl.class, AiGenerationCandidateServiceImpl.class,
        MaterialServiceImpl.class, LaunchNodeOutputServiceImpl.class})
@ImportAutoConfiguration(TransactionAutoConfiguration.class)
public class AiGenerationResultServiceImplTest extends BaseDbUnitTest {

    private static final Integer RUNNING = AiGenerationStatusEnum.RUNNING.getStatus();
    private static final Integer SUCCEEDED = AiGenerationStatusEnum.SUCCEEDED.getStatus();
    private static final Integer FAILED = AiGenerationStatusEnum.FAILED.getStatus();
    private static final Integer CANCELED = AiGenerationStatusEnum.CANCELED.getStatus();
    private static final String URL_A = "https://dashscope-result.oss-cn-beijing.aliyuncs.com/a.png";
    private static final String URL_B = "https://dashscope-result.oss-cn-beijing.aliyuncs.com/b.png";
    private static final String URL_VIDEO = "https://dashscope-result.oss-cn-beijing.aliyuncs.com/v.mp4";
    private static final AtomicInteger REQUEST_ID_SEQ = new AtomicInteger();

    @Resource
    private AiGenerationResultServiceImpl resultService;

    @Resource
    private AiGenerationTaskMapper taskMapper;

    @Resource
    private MaterialMapper materialMapper;

    @Resource
    private MaterialCategoryMapper materialCategoryMapper;

    @Resource
    private LaunchNodeOutputMapper nodeOutputMapper;

    @Resource
    private AiGenerationCandidateMapper candidateMapper;

    @MockitoBean
    private FileApi fileApi;

    @MockitoBean
    private RedissonClient redissonClient;

    private AiGenerationTaskDO insertTask(Integer status) {
        AiGenParamsDTO params = new AiGenParamsDTO();
        params.setSizeTier("1K");
        params.setRatio("3:4");
        params.setCount(2);
        AiGenerationTaskDO task = AiGenerationTaskDO.builder()
                .processId(100L).nodeCode("IMAGE_GENERATION").styleId(7L)
                .genType(AiGenTypeEnum.IMAGE.getType()).modelId(66L)
                .params(params).promptId(0L).promptSnapshot("a white dress")
                .requestId("req-" + REQUEST_ID_SEQ.incrementAndGet()).externalTaskId("").status(status)
                .errorMsg("").retryCount(0).build();
        taskMapper.insert(task);
        return task;
    }

    private static byte[] png(int width, int height) {
        try {
            BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(image, "png", out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException(ex);
        }
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> assetsOf(LaunchNodeOutputDO output) {
        return (List<Map<String, Object>>) output.getContent();
    }

    // ========== transferAndWriteBack ==========

    @Test
    public void testTransferAndWriteBack_success_materialAndNodeOutput() {
        AiGenerationTaskDO task = insertTask(RUNNING);
        byte[] imageA = png(768, 1024);
        byte[] imageB = png(1024, 1024);
        when(fileApi.createFile(any(byte[].class), anyString(), eq("flymoo/ai"), anyString()))
                .thenReturn("https://file.example.com/flymoo/ai/a.png", "https://file.example.com/flymoo/ai/b.png");

        try (MockedStatic<HttpUtil> http = mockStatic(HttpUtil.class)) {
            http.when(() -> HttpUtil.downloadBytes(URL_A)).thenReturn(imageA);
            http.when(() -> HttpUtil.downloadBytes(URL_B)).thenReturn(imageB);

            resultService.transferAndWriteBack(task, List.of(URL_A, URL_B));
        }

        // 1. 任务终态 + 结果素材 ID
        AiGenerationTaskDO loaded = taskMapper.selectById(task.getId());
        assertEquals(SUCCEEDED, loaded.getStatus());
        assertEquals(2, loaded.getResultMaterialIds().size());

        // 2. 素材：source=2 AI生成，materialType 冗余自「AI生成」图片分类，分辨率取实际像素
        List<MaterialDO> materials = materialMapper.selectList();
        assertEquals(2, materials.size());
        MaterialDO first = materials.get(0);
        assertEquals(MaterialSourceEnum.AI_GENERATED.getSource(), first.getSource());
        assertEquals(MaterialTypeEnum.IMAGE.getType(), first.getMaterialType());
        assertEquals("768x1024", first.getResolution());
        assertEquals("https://file.example.com/flymoo/ai/a.png", first.getFileUrl());
        assertEquals("1024x1024", materials.get(1).getResolution());
        assertEquals(loaded.getResultMaterialIds(), materials.stream().map(MaterialDO::getId).toList());

        // 3. AI 生成分类：type 必须为图片，否则 materialType 会错
        MaterialCategoryDO category = materialCategoryMapper.selectById(first.getCategoryId());
        assertEquals("AI生成", category.getName());
        assertEquals(MaterialTypeEnum.IMAGE.getType(), category.getType());

        // 4. 节点输出：可被下游「数据引用」解析
        LaunchNodeOutputDO output = nodeOutputMapper.selectByUnique(100L, "IMAGE_GENERATION", 7L, "model");
        assertNotNull(output);
        assertEquals("ImageAsset[]", output.getDataType());
        assertEquals(String.valueOf(task.getId()), output.getTaskId());
        List<Map<String, Object>> assets = assetsOf(output);
        assertEquals(2, assets.size());
        assertEquals(first.getId().intValue(), ((Number) assets.get(0).get("materialId")).intValue());
        assertEquals("https://file.example.com/flymoo/ai/a.png", assets.get(0).get("url"));
        assertEquals("768x1024", assets.get(0).get("resolution"));
        assertNotNull(assets.get(0).get("name"));

        // 5. 031：转存同时登记生成候选（GENERATED / 候选态），按素材一一对应
        List<AiGenerationCandidateDO> candidates = candidateMapper.selectListByTaskId(task.getId());
        assertEquals(2, candidates.size());
        for (AiGenerationCandidateDO candidate : candidates) {
            assertEquals(task.getId(), candidate.getTaskId());
            assertEquals(100L, candidate.getProcessId());
            assertEquals("IMAGE_GENERATION", candidate.getNodeCode());
            assertEquals(7L, candidate.getStyleId());
            assertEquals(AiGenTypeEnum.IMAGE.getType(), candidate.getGenType());
            assertEquals(AiCandidateSourceEnum.GENERATED.getSourceType(), candidate.getSourceType());
            assertEquals(AiCandidateSelectStatusEnum.CANDIDATE.getStatus(), candidate.getSelectStatus());
            assertNull(candidate.getSelectedBy());
            assertNull(candidate.getSelectedAt());
            assertNull(candidate.getParentCandidateId());
            assertNotNull(candidate.getMaterialId());
            assertFalse(candidate.getFileUrl().isEmpty());
            assertFalse(candidate.getResolution().isEmpty());
        }
        assertEquals(List.of("768x1024", "1024x1024"),
                candidates.stream().map(AiGenerationCandidateDO::getResolution).toList());
    }

    @Test
    public void testTransferAndWriteBack_reusesExistingAiCategory() {
        materialCategoryMapper.insert(MaterialCategoryDO.builder()
                .name("AI生成").type(MaterialTypeEnum.IMAGE.getType()).sort(90).status(0).build());
        AiGenerationTaskDO task = insertTask(RUNNING);
        when(fileApi.createFile(any(byte[].class), anyString(), anyString(), anyString()))
                .thenReturn("https://file.example.com/a.png");

        try (MockedStatic<HttpUtil> http = mockStatic(HttpUtil.class)) {
            http.when(() -> HttpUtil.downloadBytes(URL_A)).thenReturn(png(64, 64));
            resultService.transferAndWriteBack(task, List.of(URL_A));
        }

        assertEquals(1L, materialCategoryMapper.selectCount());
    }

    @Test
    public void testTransferAndWriteBack_discardsLateResultWhenNotRunning() {
        for (Integer status : List.of(CANCELED, SUCCEEDED, FAILED, AiGenerationStatusEnum.PENDING.getStatus())) {
            AiGenerationTaskDO task = insertTask(status);

            resultService.transferAndWriteBack(task, List.of(URL_A));

            assertEquals(status, taskMapper.selectById(task.getId()).getStatus());
        }
        // 不落素材、不回写、不转存
        assertEquals(0L, materialMapper.selectCount());
        assertEquals(0L, nodeOutputMapper.selectCount());
        verifyNoInteractions(fileApi);
    }

    @Test
    public void testTransferAndWriteBack_taskMissing_discarded() {
        AiGenerationTaskDO ghost = AiGenerationTaskDO.builder().id(999L).build();

        resultService.transferAndWriteBack(ghost, List.of(URL_A));

        verifyNoInteractions(fileApi);
        assertEquals(0L, materialMapper.selectCount());
    }

    @Test
    public void testTransferAndWriteBack_downloadRetriesTwiceThenFails() {
        AiGenerationTaskDO task = insertTask(RUNNING);

        try (MockedStatic<HttpUtil> http = mockStatic(HttpUtil.class)) {
            http.when(() -> HttpUtil.downloadBytes(URL_A)).thenThrow(new IllegalStateException("connection reset"));

            assertThrows(RuntimeException.class, () -> resultService.transferAndWriteBack(task, List.of(URL_A)));

            // 首次 + 2 次重试
            http.verify(() -> HttpUtil.downloadBytes(URL_A), times(3));
        }

        // 整体回滚：不写半截素材/节点输出，任务保持 RUNNING 交上层置失败
        assertEquals(0L, materialMapper.selectCount());
        assertEquals(0L, nodeOutputMapper.selectCount());
        assertEquals(RUNNING, taskMapper.selectById(task.getId()).getStatus());
        verifyNoInteractions(fileApi);
    }

    @Test
    public void testTransferAndWriteBack_downloadSucceedsOnRetry() {
        AiGenerationTaskDO task = insertTask(RUNNING);
        when(fileApi.createFile(any(byte[].class), anyString(), anyString(), anyString()))
                .thenReturn("https://file.example.com/a.png");

        try (MockedStatic<HttpUtil> http = mockStatic(HttpUtil.class)) {
            http.when(() -> HttpUtil.downloadBytes(URL_A))
                    .thenThrow(new IllegalStateException("timeout"))
                    .thenReturn(png(32, 16));

            resultService.transferAndWriteBack(task, List.of(URL_A));
        }

        assertEquals(SUCCEEDED, taskMapper.selectById(task.getId()).getStatus());
        assertEquals("32x16", materialMapper.selectList().get(0).getResolution());
    }

    @Test
    public void testTransferAndWriteBack_canceledDuringTransfer_rollsBackEverything() {
        AiGenerationTaskDO task = insertTask(RUNNING);
        // 转存过程中被取消：updateSucceeded 条件不命中 → 整体回滚，不落素材/不回写
        when(fileApi.createFile(any(byte[].class), anyString(), anyString(), anyString()))
                .thenAnswer(invocation -> {
                    taskMapper.cancel(task.getId());
                    return "https://file.example.com/a.png";
                });

        try (MockedStatic<HttpUtil> http = mockStatic(HttpUtil.class)) {
            http.when(() -> HttpUtil.downloadBytes(URL_A)).thenReturn(png(64, 64));

            assertServiceException(() -> resultService.transferAndWriteBack(task, List.of(URL_A)),
                    AI_TASK_STATUS_INVALID);
        }

        assertEquals(0L, materialMapper.selectCount());
        assertEquals(0L, nodeOutputMapper.selectCount());
        assertEquals(0L, candidateMapper.selectCount());
        assertNull(taskMapper.selectById(task.getId()).getResultMaterialIds());
    }

    @Test
    public void testTransferAndWriteBack_upsertOverwritesPreviousBatch() {
        AiGenerationTaskDO first = insertTask(RUNNING);
        when(fileApi.createFile(any(byte[].class), anyString(), anyString(), anyString()))
                .thenReturn("https://file.example.com/old.png");
        try (MockedStatic<HttpUtil> http = mockStatic(HttpUtil.class)) {
            http.when(() -> HttpUtil.downloadBytes(URL_A)).thenReturn(png(64, 64));
            resultService.transferAndWriteBack(first, List.of(URL_A));
        }

        AiGenerationTaskDO second = insertTask(RUNNING);
        when(fileApi.createFile(any(byte[].class), anyString(), anyString(), anyString()))
                .thenReturn("https://file.example.com/new.png");
        try (MockedStatic<HttpUtil> http = mockStatic(HttpUtil.class)) {
            http.when(() -> HttpUtil.downloadBytes(URL_B)).thenReturn(png(128, 128));
            resultService.transferAndWriteBack(second, List.of(URL_B));
        }

        // 同（流程+节点+款式+model）唯一键：覆盖而非新增
        assertEquals(1L, nodeOutputMapper.selectCount());
        LaunchNodeOutputDO output = nodeOutputMapper.selectByUnique(100L, "IMAGE_GENERATION", 7L, "model");
        assertEquals("https://file.example.com/new.png", assetsOf(output).get(0).get("url"));
        assertEquals(String.valueOf(second.getId()), output.getTaskId());
    }

    @Test
    public void testTransferAndWriteBack_postUpscaleResolution_recordsActualPixels() {
        // 009：超分在转存前完成，下载字节即超分后实际像素（如原生 ×3），
        // resolution 取真实宽高而非请求档位（详设 §7.4）。此处用 960x540 代表超分后输出。
        AiGenerationTaskDO task = insertTask(RUNNING);
        when(fileApi.createFile(any(byte[].class), anyString(), anyString(), anyString()))
                .thenReturn("https://file.example.com/4k.png");

        try (MockedStatic<HttpUtil> http = mockStatic(HttpUtil.class)) {
            http.when(() -> HttpUtil.downloadBytes(URL_A)).thenReturn(png(960, 540));

            resultService.transferAndWriteBack(task, List.of(URL_A));
        }

        assertEquals("960x540", materialMapper.selectList().get(0).getResolution());
        LaunchNodeOutputDO output = nodeOutputMapper.selectByUnique(100L, "IMAGE_GENERATION", 7L, "model");
        assertEquals("960x540", assetsOf(output).get(0).get("resolution"));
    }

    // ========== markFailed ==========

    @Test
    public void testMarkFailed_sanitizesSecrets() {
        AiGenerationTaskDO task = insertTask(RUNNING);

        resultService.markFailed(task.getId(),
                "401 Unauthorized Authorization: Bearer sk-abcdef1234567890 apiKey=SECRET_VALUE_123");

        String errorMsg = taskMapper.selectById(task.getId()).getErrorMsg();
        assertEquals(FAILED, taskMapper.selectById(task.getId()).getStatus());
        assertFalse(errorMsg.contains("sk-abcdef1234567890"), errorMsg);
        assertFalse(errorMsg.contains("SECRET_VALUE_123"), errorMsg);
        assertTrue(errorMsg.contains("401 Unauthorized"), errorMsg);
    }

    @Test
    public void testMarkFailed_truncatesToColumnLength() {
        AiGenerationTaskDO task = insertTask(RUNNING);

        resultService.markFailed(task.getId(), "x".repeat(4000));

        assertEquals(1024, taskMapper.selectById(task.getId()).getErrorMsg().length());
    }

    @Test
    public void testMarkFailed_nullMessageBecomesEmpty() {
        AiGenerationTaskDO task = insertTask(RUNNING);

        resultService.markFailed(task.getId(), null);

        assertEquals(FAILED, taskMapper.selectById(task.getId()).getStatus());
        assertEquals("", taskMapper.selectById(task.getId()).getErrorMsg());
    }

    @Test
    public void testMarkFailed_canceledNotOverwritten() {
        AiGenerationTaskDO task = insertTask(CANCELED);

        resultService.markFailed(task.getId(), "late failure");

        assertEquals(CANCELED, taskMapper.selectById(task.getId()).getStatus());
        assertEquals("", taskMapper.selectById(task.getId()).getErrorMsg());
    }

    // ========== 010 transferVideo ==========

    private AiGenerationTaskDO insertVideoTask(Integer status) {
        AiGenParamsDTO params = new AiGenParamsDTO();
        params.setDurationSeconds(5);
        params.setRatio("16:9");
        params.setCount(1);
        AiGenerationTaskDO task = AiGenerationTaskDO.builder()
                .processId(100L).nodeCode("VIDEO_PRODUCTION").styleId(7L)
                .genType(AiGenTypeEnum.VIDEO.getType()).modelId(66L)
                .params(params).promptId(0L).promptSnapshot("a dress rotating")
                .requestId("req-v-" + REQUEST_ID_SEQ.incrementAndGet()).externalTaskId("").status(status)
                .errorMsg("").retryCount(0).build();
        taskMapper.insert(task);
        return task;
    }

    @Test
    public void testTransferVideo_success_materialTypeVideoAndNodeOutput() {
        AiGenerationTaskDO task = insertVideoTask(RUNNING);
        byte[] video = new byte[]{1, 2, 3};
        when(fileApi.createFile(any(byte[].class), anyString(), eq("flymoo/ai"), eq("video/mp4")))
                .thenReturn("https://file.example.com/flymoo/ai/v.mp4");

        try (MockedStatic<HttpUtil> http = mockStatic(HttpUtil.class)) {
            http.when(() -> HttpUtil.downloadBytes(URL_VIDEO)).thenReturn(video);

            resultService.transferAndWriteBack(task, List.of(URL_VIDEO));
        }

        AiGenerationTaskDO loaded = taskMapper.selectById(task.getId());
        assertEquals(SUCCEEDED, loaded.getStatus());
        assertEquals(1, loaded.getResultMaterialIds().size());

        // 素材：source=2 AI生成，materialType=VIDEO，视频不解析像素 → resolution 空串
        List<MaterialDO> materials = materialMapper.selectList();
        assertEquals(1, materials.size());
        MaterialDO material = materials.get(0);
        assertEquals(MaterialSourceEnum.AI_GENERATED.getSource(), material.getSource());
        assertEquals(MaterialTypeEnum.VIDEO.getType(), material.getMaterialType());
        assertEquals("", material.getResolution());
        assertEquals("https://file.example.com/flymoo/ai/v.mp4", material.getFileUrl());
        assertEquals(loaded.getResultMaterialIds(), materials.stream().map(MaterialDO::getId).toList());

        // AI 生成分类：type 必须为视频
        MaterialCategoryDO category = materialCategoryMapper.selectById(material.getCategoryId());
        assertEquals("AI生成", category.getName());
        assertEquals(MaterialTypeEnum.VIDEO.getType(), category.getType());

        // 节点输出：videos / VideoAsset[]，可被下游「数据引用」解析
        LaunchNodeOutputDO output = nodeOutputMapper.selectByUnique(100L, "VIDEO_PRODUCTION", 7L, "videos");
        assertNotNull(output);
        assertEquals("VideoAsset[]", output.getDataType());
        assertEquals(String.valueOf(task.getId()), output.getTaskId());
        List<Map<String, Object>> assets = assetsOf(output);
        assertEquals(1, assets.size());
        assertEquals(material.getId().intValue(), ((Number) assets.get(0).get("materialId")).intValue());
        assertEquals("https://file.example.com/flymoo/ai/v.mp4", assets.get(0).get("url"));
        assertEquals("", assets.get(0).get("resolution"));
        assertNotNull(assets.get(0).get("name"));

        // 031：视频转存同样登记生成候选，分辨率空串
        List<AiGenerationCandidateDO> candidates = candidateMapper.selectListByTaskId(task.getId());
        assertEquals(1, candidates.size());
        assertEquals(AiCandidateSourceEnum.GENERATED.getSourceType(), candidates.get(0).getSourceType());
        assertEquals(AiCandidateSelectStatusEnum.CANDIDATE.getStatus(), candidates.get(0).getSelectStatus());
        assertEquals("VIDEO_PRODUCTION", candidates.get(0).getNodeCode());
        assertEquals("", candidates.get(0).getResolution());
        assertEquals(material.getId(), candidates.get(0).getMaterialId());
    }

    @Test
    public void testTransferVideo_multipleResults_allTransferred() {
        AiGenerationTaskDO task = insertVideoTask(RUNNING);
        String urlB = "https://dashscope-result.oss-cn-beijing.aliyuncs.com/v2.mp4";
        when(fileApi.createFile(any(byte[].class), anyString(), eq("flymoo/ai"), eq("video/mp4")))
                .thenReturn("https://file.example.com/v1.mp4", "https://file.example.com/v2.mp4");

        try (MockedStatic<HttpUtil> http = mockStatic(HttpUtil.class)) {
            http.when(() -> HttpUtil.downloadBytes(URL_VIDEO)).thenReturn(new byte[]{1});
            http.when(() -> HttpUtil.downloadBytes(urlB)).thenReturn(new byte[]{2});

            resultService.transferAndWriteBack(task, List.of(URL_VIDEO, urlB));
        }

        assertEquals(2, taskMapper.selectById(task.getId()).getResultMaterialIds().size());
        assertEquals(2, materialMapper.selectCount());
        LaunchNodeOutputDO output = nodeOutputMapper.selectByUnique(100L, "VIDEO_PRODUCTION", 7L, "videos");
        assertEquals(2, assetsOf(output).size());
    }

    @Test
    public void testTransferVideo_discardsLateResultWhenNotRunning() {
        for (Integer status : List.of(CANCELED, SUCCEEDED, FAILED, AiGenerationStatusEnum.PENDING.getStatus())) {
            AiGenerationTaskDO task = insertVideoTask(status);

            resultService.transferAndWriteBack(task, List.of(URL_VIDEO));

            assertEquals(status, taskMapper.selectById(task.getId()).getStatus());
        }
        assertEquals(0L, materialMapper.selectCount());
        assertEquals(0L, nodeOutputMapper.selectCount());
        verifyNoInteractions(fileApi);
    }

    @Test
    public void testTransferVideo_canceledDuringTransfer_rollsBackEverything() {
        AiGenerationTaskDO task = insertVideoTask(RUNNING);
        when(fileApi.createFile(any(byte[].class), anyString(), anyString(), anyString()))
                .thenAnswer(invocation -> {
                    taskMapper.cancel(task.getId());
                    return "https://file.example.com/v.mp4";
                });

        try (MockedStatic<HttpUtil> http = mockStatic(HttpUtil.class)) {
            http.when(() -> HttpUtil.downloadBytes(URL_VIDEO)).thenReturn(new byte[]{1});

            assertServiceException(() -> resultService.transferAndWriteBack(task, List.of(URL_VIDEO)),
                    AI_TASK_STATUS_INVALID);
        }

        assertEquals(0L, materialMapper.selectCount());
        assertEquals(0L, nodeOutputMapper.selectCount());
        assertEquals(0L, candidateMapper.selectCount());
        assertNull(taskMapper.selectById(task.getId()).getResultMaterialIds());
    }

    @Test
    public void testTransferVideo_downloadRetriesTwiceThenFails() {
        AiGenerationTaskDO task = insertVideoTask(RUNNING);

        try (MockedStatic<HttpUtil> http = mockStatic(HttpUtil.class)) {
            http.when(() -> HttpUtil.downloadBytes(URL_VIDEO)).thenThrow(new IllegalStateException("connection reset"));

            assertThrows(RuntimeException.class, () -> resultService.transferAndWriteBack(task, List.of(URL_VIDEO)));

            http.verify(() -> HttpUtil.downloadBytes(URL_VIDEO), times(3));
        }

        assertEquals(0L, materialMapper.selectCount());
        assertEquals(0L, nodeOutputMapper.selectCount());
        assertEquals(RUNNING, taskMapper.selectById(task.getId()).getStatus());
        verifyNoInteractions(fileApi);
    }

}