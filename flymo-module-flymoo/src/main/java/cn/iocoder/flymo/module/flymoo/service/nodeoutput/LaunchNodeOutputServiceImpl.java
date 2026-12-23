package cn.iocoder.flymo.module.flymoo.service.nodeoutput;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.flymo.module.flymoo.controller.admin.nodeoutput.vo.ImageAssetDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.nodeoutput.vo.NodeOutputResolveReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.nodeoutput.vo.NodeOutputResolveRespDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.nodeoutput.vo.VideoAssetDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.aigeneration.AiGenerationTaskDO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.task.LaunchNodeOutputDO;
import cn.iocoder.flymo.module.flymoo.dal.mysql.task.LaunchNodeOutputMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.validation.annotation.Validated;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

import static cn.iocoder.flymo.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.NODE_OUTPUT_NOT_EXISTS;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.OUTPUT_TYPE_MISMATCH;

/**
 * 上新节点输出 Service 实现类
 */
@Service
@Validated
@Slf4j
public class LaunchNodeOutputServiceImpl implements LaunchNodeOutputService {

    private static final String OUTPUT_LOCK_PREFIX = "flymoo:node-output:";
    private static final ConcurrentHashMap<String, ReentrantLock> LOCAL_OUTPUT_LOCKS = new ConcurrentHashMap<>();

    private static final String STYLE_SCOPE_ALL = "ALL";
    private static final String OUTPUT_CODE_IMAGES = "images";
    private static final String DATA_TYPE_IMAGE_ASSETS = "ImageAsset[]";
    private static final String OUTPUT_CODE_VIDEOS = "videos";
    private static final String DATA_TYPE_VIDEO_ASSETS = "VideoAsset[]";
    private static final String OUTPUT_CODE_MODEL = "model";
    private static final String OUTPUT_CODE_COLOR_CORRECTED = "colorCorrected";
    private static final String OUTPUT_CODE_RESHOOT = "reshoot";
    private static final String OUTPUT_CODE_ACTION = "action";

    @Resource
    private LaunchNodeOutputMapper nodeOutputMapper;

    /**
     * 单测环境无 Redis 时降级为 JVM 锁；生产环境由 Redisson 提供跨节点互斥。
     */
    @Autowired(required = false)
    private RedissonClient redissonClient;

    @Override
    public NodeOutputResolveRespDTO resolve(NodeOutputResolveReqDTO req) {
        // styleScope=ALL（含缺省）→ style_id=0 流程级；指定款式 → style_id=req.styleId
        Long styleId = isAllStyleScope(req.getStyleScope()) ? 0L : req.getStyleId();
        LaunchNodeOutputDO out = nodeOutputMapper.selectByUnique(
                req.getProcessId(), req.getSourceNodeCode(), styleId, req.getOutputCode());
        if (out == null) {
            throw exception(NODE_OUTPUT_NOT_EXISTS);
        }
        // 引用方声明类型由后端强制比对，前端仅传 expectedDataType 并展示错误码
        if (StrUtil.isNotBlank(req.getExpectedDataType())
                && !req.getExpectedDataType().equals(out.getDataType())) {
            throw exception(OUTPUT_TYPE_MISMATCH);
        }
        NodeOutputResolveRespDTO resp = new NodeOutputResolveRespDTO();
        resp.setDataType(out.getDataType());
        resp.setContent(out.getContent());
        resp.setSourceNodeCode(req.getSourceNodeCode());
        resp.setOutputCode(req.getOutputCode());
        return resp;
    }

    @Override
    public void upsertAiOutput(AiGenerationTaskDO task, List<ImageAssetDTO> assets) {
        String outputCode = resolveImageOutputCode(task.getNodeCode());
        Long styleId = task.getStyleId() == null ? 0L : task.getStyleId();
        withOutputLock(outputLockKey(task.getProcessId(), task.getNodeCode(), styleId, outputCode), () -> {
            Object content = task.getPlanId() == null ? assets
                    : mergePlanContent(task, outputCode, DATA_TYPE_IMAGE_ASSETS, assets);
            nodeOutputMapper.upsert(LaunchNodeOutputDO.builder()
                    .processId(task.getProcessId())
                    .nodeCode(task.getNodeCode())
                    .styleId(styleId)
                    .outputCode(outputCode)
                    .dataType(DATA_TYPE_IMAGE_ASSETS)
                    .content(content)
                    .taskId(String.valueOf(task.getId()))
                    .build());
            return null;
        });
    }

    @Override
    public void upsertAiVideoOutput(AiGenerationTaskDO task, List<VideoAssetDTO> assets) {
        Long styleId = task.getStyleId() == null ? 0L : task.getStyleId();
        withOutputLock(outputLockKey(task.getProcessId(), task.getNodeCode(), styleId, OUTPUT_CODE_VIDEOS), () -> {
            Object content = task.getPlanId() == null ? assets
                    : mergePlanContent(task, OUTPUT_CODE_VIDEOS, DATA_TYPE_VIDEO_ASSETS, assets);
            nodeOutputMapper.upsert(LaunchNodeOutputDO.builder()
                    .processId(task.getProcessId())
                    .nodeCode(task.getNodeCode())
                    .styleId(styleId)
                    .outputCode(OUTPUT_CODE_VIDEOS)
                    .dataType(DATA_TYPE_VIDEO_ASSETS)
                    .content(content)
                    .taskId(String.valueOf(task.getId()))
                    .build());
            return null;
        });
    }

    private String outputLockKey(Long processId, String nodeCode, Long styleId, String outputCode) {
        return OUTPUT_LOCK_PREFIX + processId + ":" + nodeCode + ":" + styleId + ":" + outputCode;
    }

    /**
     * 同一输出键的“读旧内容 → 合并 → 覆盖写回”必须串行；锁覆盖到外层事务提交之后，
     * 防止并发矩阵任务读到旧快照导致覆盖丢失或唯一键冲突。
     */
    private <T> T withOutputLock(String fullLockKey, Supplier<T> action) {
        RLock redissonLock = redissonClient == null ? null : redissonClient.getLock(fullLockKey);
        ReentrantLock localLock = redissonLock == null
                ? LOCAL_OUTPUT_LOCKS.computeIfAbsent(fullLockKey, key -> new ReentrantLock()) : null;
        if (redissonLock != null) {
            redissonLock.lock();
        } else {
            localLock.lock();
        }
        try {
            T result = action.get();
            if (TransactionSynchronizationManager.isSynchronizationActive()) {
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override
                    public void afterCompletion(int status) {
                        releaseOutputLock(redissonLock, localLock);
                    }
                });
            } else {
                releaseOutputLock(redissonLock, localLock);
            }
            return result;
        } catch (RuntimeException | Error ex) {
            releaseOutputLock(redissonLock, localLock);
            throw ex;
        }
    }

    private void releaseOutputLock(RLock redissonLock, ReentrantLock localLock) {
        try {
            if (redissonLock != null) {
                if (redissonLock.isHeldByCurrentThread()) {
                    redissonLock.unlock();
                }
            } else if (localLock != null && localLock.isHeldByCurrentThread()) {
                localLock.unlock();
            }
        } catch (RuntimeException ex) {
            log.warn("[releaseOutputLock][释放节点输出锁失败：{}]", ex.getMessage());
        }
    }

    /**
     * 图片类 AI 节点回写到节点表单自身定义的输出编码，供本节点回显与审核节点「数据引用」解析
     */
    private String resolveImageOutputCode(String nodeCode) {
        if (nodeCode == null) {
            return OUTPUT_CODE_IMAGES;
        }
        return switch (nodeCode) {
            case "IMAGE_GENERATION" -> OUTPUT_CODE_MODEL;
            case "STILL_IMAGE_COLOR_CORRECTION" -> OUTPUT_CODE_COLOR_CORRECTED;
            case "STILL_PHOTO_RESHOOT" -> OUTPUT_CODE_RESHOOT;
            case "IMAGE_GENERATION_AFTER_L1" -> OUTPUT_CODE_ACTION;
            default -> OUTPUT_CODE_IMAGES;
        };
    }

    /**
     * 计划任务回写：保留其他计划项的成功结果，仅替换当前计划项（重跑）的旧资产
     */
    private Object mergePlanContent(AiGenerationTaskDO task, String outputCode, String dataType,
                                    List<?> newAssets) {
        Long styleId = task.getStyleId() == null ? 0L : task.getStyleId();
        LaunchNodeOutputDO existing = nodeOutputMapper.selectByUnique(
                task.getProcessId(), task.getNodeCode(), styleId, outputCode);
        List<Object> merged = new ArrayList<>();
        if (existing != null && existing.getContent() instanceof List<?> oldList) {
            for (Object old : oldList) {
                Long oldPlanItemId = extractPlanItemId(old);
                if (task.getPlanItemId() != null && Objects.equals(oldPlanItemId, task.getPlanItemId())) {
                    continue;
                }
                merged.add(old);
            }
        }
        merged.addAll(newAssets);
        return merged;
    }

    private Long extractPlanItemId(Object asset) {
        if (asset instanceof Map<?, ?> map) {
            Object value = map.get("planItemId");
            if (value instanceof Number number) {
                return number.longValue();
            }
            if (value instanceof String str && StrUtil.isNotBlank(str)) {
                try {
                    return Long.valueOf(str);
                } catch (NumberFormatException ignored) {
                    return null;
                }
            }
            return null;
        }
        if (asset instanceof ImageAssetDTO image) {
            return image.getPlanItemId();
        }
        if (asset instanceof VideoAssetDTO video) {
            return video.getPlanItemId();
        }
        return null;
    }

    private boolean isAllStyleScope(String styleScope) {
        return StrUtil.isBlank(styleScope) || STYLE_SCOPE_ALL.equals(styleScope);
    }

}