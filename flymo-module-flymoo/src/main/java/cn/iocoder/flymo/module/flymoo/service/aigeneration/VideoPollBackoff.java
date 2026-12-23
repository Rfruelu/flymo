package cn.iocoder.flymo.module.flymoo.service.aigeneration;

import java.time.Duration;
import java.time.LocalDateTime;

/**
 * 视频轮询退避（详设 §7.3）：{@code next_poll_time = now + clamp(base * 2^floor(elapsed/base), base, 300s)}，
 * {@code elapsed = now - create_time}，base 取 {@code flymoo.ai.poll-video-seconds}（默认 30s），上限 5min。
 */
public final class VideoPollBackoff {

    /**
     * 退避上限 5 分钟
     */
    public static final long MAX_INTERVAL_SECONDS = 300L;

    private VideoPollBackoff() {
    }

    /**
     * 计算下次轮询间隔（秒）：随已耗时指数递增（×2），钳制到 [base, 300]。
     */
    public static long intervalSeconds(long elapsedSeconds, long baseSeconds) {
        long base = Math.max(1L, baseSeconds);
        long exponent = Math.max(0L, elapsedSeconds) / base;
        // 指数封顶避免溢出；超过上限的间隔一律钳制到 300s
        long factor = 1L << Math.min(exponent, 20);
        long interval = base * factor;
        return Math.max(base, Math.min(interval, MAX_INTERVAL_SECONDS));
    }

    public static LocalDateTime nextPollTime(LocalDateTime createTime, LocalDateTime now, long baseSeconds) {
        long elapsed = Duration.between(createTime, now).getSeconds();
        return now.plusSeconds(intervalSeconds(elapsed, baseSeconds));
    }

}