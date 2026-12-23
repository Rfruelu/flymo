package cn.iocoder.flymo.module.flymoo.framework.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.Map;

/**
 * 飞飞牛配置项，对应 {@code flymoo.*}，明细见详设 §10.1
 */
@ConfigurationProperties(prefix = "flymoo")
@Data
public class FlymooProperties {

    private Ai ai = new Ai();

    private Sample sample = new Sample();

    @Data
    public static class Sample {

        /**
         * 退板日期规则：入库满几天进入退板候选
         */
        private Integer returnBoardDays = 30;

        /**
         * 退板销量规则：销量低于该阈值建议退板
         */
        private Integer salesThreshold = 50;
    }

    @Data
    public static class Ai {

        /**
         * 图片生成线程池（详设 §5.8）
         */
        private ImageExecutor imageExecutor = new ImageExecutor();

        /**
         * 图片尺寸档位与原生上限（详设 §5.8.2）
         */
        private Image image = new Image();

        /**
         * 4K 超分（详设 §5.8.2）
         */
        private Upscale upscale = new Upscale();

        /**
         * 视频轮询起始间隔，秒；指数退避上限 5 分钟（详设 §7.3）
         */
        private Integer pollVideoSeconds = 30;

        /**
         * 视频生成总超时，分钟
         */
        private Integer videoTimeoutMinutes = 30;

        /**
         * 视频提交重试次数
         */
        private Integer submitRetry = 2;

        /**
         * 视频提交超时，秒
         */
        private Integer submitTimeoutSeconds = 10;
    }

    @Data
    public static class ImageExecutor {

        private Integer core = 2;

        private Integer max = 4;

        private Integer queue = 50;
    }

    @Data
    public static class Image {

        /**
         * 档位 → 目标长边，如 1K:1024,2K:1440,4K:3840
         */
        private Map<String, Integer> tierLongEdge = Map.of("1K", 1024, "2K", 1440, "4K", 3840);

        /**
         * 模型原生单边上限（万相 wanx2.1 为 1440）
         */
        private Integer maxSide = 1440;

        /**
         * 生图 + 超分总超时，分钟
         */
        private Integer timeoutMinutes = 10;
    }

    @Data
    public static class Upscale {

        private Boolean enabled = true;

        private String provider = "BAILIAN";

        /**
         * ai_model 中 wanx2.1-imageedit 的记录编号
         */
        private Long modelId;

        private Integer maxFactor = 4;

        private Integer retry = 1;

        private Integer pollIntervalSeconds = 5;

        private Integer taskTimeoutSeconds = 240;
    }
}
