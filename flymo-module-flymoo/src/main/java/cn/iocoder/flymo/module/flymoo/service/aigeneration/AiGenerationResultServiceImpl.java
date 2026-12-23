package cn.iocoder.flymo.module.flymoo.service.aigeneration;

import cn.hutool.http.HttpUtil;
import cn.iocoder.flymo.module.flymoo.controller.admin.nodeoutput.vo.ImageAssetDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.nodeoutput.vo.VideoAssetDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationTaskDO;
import cn.iocoder.flymo.module.flymoo.dal.mysql.aigeneration.AiGenerationTaskMapper;
import cn.iocoder.flymo.module.flymoo.enums.AiGenTypeEnum;
import cn.iocoder.flymo.module.flymoo.enums.AiGenerationStatusEnum;
import cn.iocoder.flymo.module.flymoo.enums.MaterialTypeEnum;
import cn.iocoder.flymo.module.flymoo.service.material.MaterialService;
import cn.iocoder.flymo.module.flymoo.service.nodeoutput.LaunchNodeOutputService;
import cn.iocoder.flymo.module.infra.api.file.FileApi;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import static cn.iocoder.flymo.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.AI_TASK_STATUS_INVALID;

/**
 * AI 生成结果转存与回写 Service 实现类（详设 §7.4）
 */
@Service
@Slf4j
public class AiGenerationResultServiceImpl implements AiGenerationResultService {

    private static final String FILE_DIRECTORY = "flymoo/ai";
    private static final String IMAGE_MIME_TYPE = "image/png";
    private static final String VIDEO_MIME_TYPE = "video/mp4";
    /**
     * 首次 + 2 次重试；结果 URL 24h 时效，耗尽后只能手动 retry 重新生成
     */
    private static final int DOWNLOAD_ATTEMPTS = 3;

    @Resource
    private AiGenerationTaskMapper taskMapper;

    @Resource
    private FileApi fileApi;

    @Resource
    private MaterialService materialService;

    @Resource
    private LaunchNodeOutputService nodeOutputService;

    @Resource
    private AiGenerationCandidateService candidateService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void transferAndWriteBack(AiGenerationTaskDO task, List<String> resultUrls) {
        // 事务内重读状态：已取消/已终态的迟到结果直接丢弃，不落素材、不回写
        AiGenerationTaskDO latest = taskMapper.selectById(task.getId());
        if (latest == null || !Objects.equals(latest.getStatus(), AiGenerationStatusEnum.RUNNING.getStatus())) {
            log.info("[transferAndWriteBack][taskId({}) 状态({}) 非生成中，丢弃迟到结果]",
                    task.getId(), latest == null ? null : latest.getStatus());
            return;
        }
        if (AiGenTypeEnum.VIDEO.getType().equals(task.getGenType())) {
            transferVideo(task, resultUrls);
        } else {
            transferImage(task, resultUrls);
        }
    }

    private void transferImage(AiGenerationTaskDO task, List<String> resultUrls) {
        List<Long> materialIds = new ArrayList<>();
        List<ImageAssetDTO> assets = new ArrayList<>();
        List<AiGenerationCandidateService.GeneratedResult> candidates = new ArrayList<>();
        for (int i = 0; i < resultUrls.size(); i++) {
            byte[] bytes = download(resultUrls.get(i));
            String name = "ai-" + task.getId() + "-" + (i + 1) + ".png";
            String fileUrl = fileApi.createFile(bytes, name, FILE_DIRECTORY, IMAGE_MIME_TYPE);
            BufferedImage image = readImage(bytes);
            Integer width = image == null ? null : image.getWidth();
            Integer height = image == null ? null : image.getHeight();
            Long materialId = materialService.registerAiGenerated(name, fileUrl, width, height);
            materialIds.add(materialId);

            ImageAssetDTO asset = new ImageAssetDTO();
            asset.setMaterialId(materialId);
            asset.setUrl(fileUrl);
            asset.setName(name);
            asset.setResolution(width != null && height != null ? width + "x" + height : "");
            asset.setPlanItemId(task.getPlanItemId());
            assets.add(asset);
            candidates.add(new AiGenerationCandidateService.GeneratedResult(
                    materialId, fileUrl, name, asset.getResolution()));
        }
        // 转存期间被取消：条件 UPDATE 不命中 → 抛异常整体回滚，不写半截节点输出
        if (!taskMapper.updateSucceeded(task.getId(), materialIds)) {
            throw exception(AI_TASK_STATUS_INVALID);
        }
        candidateService.recordGeneratedCandidates(task, candidates);
        nodeOutputService.upsertAiOutput(task, assets);
    }

    private void transferVideo(AiGenerationTaskDO task, List<String> resultUrls) {
        List<Long> materialIds = new ArrayList<>();
        List<VideoAssetDTO> assets = new ArrayList<>();
        List<AiGenerationCandidateService.GeneratedResult> candidates = new ArrayList<>();
        for (int i = 0; i < resultUrls.size(); i++) {
            byte[] bytes = download(resultUrls.get(i));
            String name = "ai-" + task.getId() + "-" + (i + 1) + ".mp4";
            String fileUrl = fileApi.createFile(bytes, name, FILE_DIRECTORY, VIDEO_MIME_TYPE);
            // 视频不解析像素：resolution 落空串，material_type=VIDEO
            Long materialId = materialService.registerAiGenerated(name, fileUrl, null, null,
                    MaterialTypeEnum.VIDEO.getType());
            materialIds.add(materialId);

            VideoAssetDTO asset = new VideoAssetDTO();
            asset.setMaterialId(materialId);
            asset.setUrl(fileUrl);
            asset.setName(name);
            asset.setResolution("");
            asset.setPlanItemId(task.getPlanItemId());
            assets.add(asset);
            candidates.add(new AiGenerationCandidateService.GeneratedResult(
                    materialId, fileUrl, name, asset.getResolution()));
        }
        if (!taskMapper.updateSucceeded(task.getId(), materialIds)) {
            throw exception(AI_TASK_STATUS_INVALID);
        }
        candidateService.recordGeneratedCandidates(task, candidates);
        nodeOutputService.upsertAiVideoOutput(task, assets);
    }

    @Override
    public void markFailed(Long taskId, String errorMsg) {
        taskMapper.markFailed(taskId, AiGenerationResultService.sanitize(errorMsg));
    }

    @Override
    public void markOutcomeUnknown(Long taskId, String errorMsg) {
        taskMapper.markOutcomeUnknown(taskId, AiGenerationResultService.sanitize(errorMsg));
    }

    private byte[] download(String url) {
        RuntimeException lastError = null;
        for (int attempt = 1; attempt <= DOWNLOAD_ATTEMPTS; attempt++) {
            try {
                return HttpUtil.downloadBytes(url);
            } catch (RuntimeException ex) {
                lastError = ex;
                log.warn("[download][结果 URL 第({})次下载失败：{}]", attempt,
                        AiGenerationResultService.sanitize(ex.getMessage()));
            }
        }
        throw lastError;
    }

    private BufferedImage readImage(byte[] bytes) {
        try {
            return ImageIO.read(new ByteArrayInputStream(bytes));
        } catch (IOException ex) {
            // 解析不到像素不阻断转存：resolution 落空串，素材仍可用
            log.warn("[readImage][结果图片解析失败：{}]", AiGenerationResultService.sanitize(ex.getMessage()));
            return null;
        }
    }

}