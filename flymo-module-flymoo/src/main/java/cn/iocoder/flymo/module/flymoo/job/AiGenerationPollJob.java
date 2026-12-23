package cn.iocoder.flymo.module.flymoo.job;

import cn.iocoder.flymo.framework.quartz.core.handler.JobHandler;
import cn.iocoder.flymo.module.flymoo.service.aigeneration.AiGenerationService;
import jakarta.annotation.Resource;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Component;

/**
 * AI 任务调度：infra 任务管理页配 cron（如 0/5 * * * * ?），handlerName=aiGenerationPollJob
 *
 * <p>图片只做兜底重投 + 超时收敛；视频轮询见 010。多实例用 Redisson 全局锁保证只有一个节点扫描。</p>
 */
@Component("aiGenerationPollJob")
public class AiGenerationPollJob implements JobHandler {

    private static final String LOCK_KEY = "flymoo:ai:poll:job";

    @Resource
    private AiGenerationService aiGenerationService;

    @Resource
    private RedissonClient redissonClient;

    @Override
    public String execute(String param) throws Exception {
        RLock lock = redissonClient.getLock(LOCK_KEY);
        if (!lock.tryLock()) {
            return "skip:another-node-polling";
        }
        try {
            return "polled:" + aiGenerationService.pollDueTasks();
        } finally {
            // 锁可能已过期被其它节点持有，直接 unlock 会抛 IllegalMonitorStateException
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

}