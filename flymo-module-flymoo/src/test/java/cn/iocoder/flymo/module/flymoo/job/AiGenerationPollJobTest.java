package cn.iocoder.flymo.module.flymoo.job;

import cn.iocoder.flymo.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.flymo.module.flymoo.service.aigeneration.AiGenerationService;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

/**
 * {@link AiGenerationPollJob} 的单元测试：Redisson 全局锁保证多节点只有一个扫描
 */
public class AiGenerationPollJobTest extends BaseMockitoUnitTest {

    private static final String LOCK_KEY = "flymoo:ai:poll:job";

    @InjectMocks
    private AiGenerationPollJob pollJob;

    @Mock
    private AiGenerationService aiGenerationService;
    @Mock
    private RedissonClient redissonClient;
    @Mock
    private RLock lock;

    private void mockLock(boolean acquired) {
        when(redissonClient.getLock(LOCK_KEY)).thenReturn(lock);
        when(lock.tryLock()).thenReturn(acquired);
    }

    @Test
    public void testExecute_lockAcquired_pollsAndUnlocks() throws Exception {
        mockLock(true);
        when(lock.isHeldByCurrentThread()).thenReturn(true);
        when(aiGenerationService.pollDueTasks()).thenReturn(3);

        assertEquals("polled:3", pollJob.execute(null));

        verify(aiGenerationService, times(1)).pollDueTasks();
        verify(lock, times(1)).unlock();
    }

    @Test
    public void testExecute_lockNotAcquired_skipsWithoutPolling() throws Exception {
        mockLock(false);

        assertEquals("skip:another-node-polling", pollJob.execute(""));

        verifyNoInteractions(aiGenerationService);
        verify(lock, never()).unlock();
    }

    @Test
    public void testExecute_pollThrows_stillUnlocks() throws Exception {
        mockLock(true);
        when(lock.isHeldByCurrentThread()).thenReturn(true);
        when(aiGenerationService.pollDueTasks()).thenThrow(new IllegalStateException("db down"));

        try {
            pollJob.execute(null);
        } catch (IllegalStateException ignored) {
            // 异常交给 infra job 记录，锁必须释放，否则后续轮次全部跳过
        }

        verify(lock, times(1)).unlock();
    }

    @Test
    public void testExecute_lockLostDuringRun_doesNotUnlockOthersLock() throws Exception {
        mockLock(true);
        // 锁已过期被其它节点持有：unlock 会抛 IllegalMonitorStateException，必须先判持有
        when(lock.isHeldByCurrentThread()).thenReturn(false);
        when(aiGenerationService.pollDueTasks()).thenReturn(0);

        assertEquals("polled:0", pollJob.execute(null));

        verify(lock, never()).unlock();
    }

    @Test
    public void testExecute_zeroDue_returnsPolledZero() throws Exception {
        mockLock(true);
        when(lock.isHeldByCurrentThread()).thenReturn(true);
        when(aiGenerationService.pollDueTasks()).thenReturn(0);

        assertEquals("polled:0", pollJob.execute(null));
    }

}