package cn.iocoder.flymo.module.flymoo.framework.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.ThreadPoolExecutor;

/**
 * 飞飞牛 AI 生成相关 Bean
 */
@Configuration
@EnableConfigurationProperties(FlymooProperties.class)
public class AiGenerationConfig {

    /**
     * 图片生成专用线程池；队列满时抛 TaskRejectedException，由执行器回退 PENDING 交给 job 重投（详设 §5.8）
     */
    @Bean(name = "flymooAiImageExecutor")
    public ThreadPoolTaskExecutor flymooAiImageExecutor(FlymooProperties properties) {
        FlymooProperties.ImageExecutor config = properties.getAi().getImageExecutor();
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(config.getCore());
        executor.setMaxPoolSize(config.getMax());
        executor.setQueueCapacity(config.getQueue());
        executor.setThreadNamePrefix("flymoo-ai-image-");
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.AbortPolicy());
        // 停机不等在途任务：任务停在 RUNNING，由恢复扫描超时收敛后手动 retry
        executor.setWaitForTasksToCompleteOnShutdown(false);
        return executor;
    }
}
