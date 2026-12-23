package cn.iocoder.flymo.module.flymoo.service.aigeneration.adapter;

import cn.iocoder.flymo.framework.common.exception.ServiceException;
import cn.iocoder.flymo.module.ai.enums.model.AiPlatformEnum;
import org.junit.jupiter.api.Test;

import java.util.List;

import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.AI_PARAM_UNSUPPORTED;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * {@link VideoGenerationAdapterRouter} 的单元测试：按 platform 建表路由，无适配器即拒（详设 §5.8）
 */
public class VideoGenerationAdapterRouterTest {

    @Test
    public void testGet_returnsAdapterByPlatform() {
        VideoGenerationAdapter seedance = mock(VideoGenerationAdapter.class);
        when(seedance.platform()).thenReturn(AiPlatformEnum.DOU_BAO.getPlatform());
        VideoGenerationAdapterRouter router = new VideoGenerationAdapterRouter(List.of(seedance));

        assertSame(seedance, router.get(AiPlatformEnum.DOU_BAO.getPlatform()));
    }

    @Test
    public void testGet_unknownPlatform_throwsParamUnsupported() {
        VideoGenerationAdapter seedance = mock(VideoGenerationAdapter.class);
        when(seedance.platform()).thenReturn(AiPlatformEnum.DOU_BAO.getPlatform());
        VideoGenerationAdapterRouter router = new VideoGenerationAdapterRouter(List.of(seedance));

        ServiceException ex = assertThrows(ServiceException.class, () -> router.get("Gemini"));
        assertEquals(AI_PARAM_UNSUPPORTED.getCode(), ex.getCode());
    }

}