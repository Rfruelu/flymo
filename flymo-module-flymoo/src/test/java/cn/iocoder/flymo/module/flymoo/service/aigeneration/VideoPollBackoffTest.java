package cn.iocoder.flymo.module.flymoo.service.aigeneration;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * {@link VideoPollBackoff} 的单元测试（纯函数）：指数退避 ×2、钳制 [base,300]、溢出封顶（详设 §7.3）
 */
public class VideoPollBackoffTest {

    @Test
    public void testInterval_elapsedZero_returnsBase() {
        assertEquals(30, VideoPollBackoff.intervalSeconds(0, 30));
    }

    @Test
    public void testInterval_belowBase_returnsBase() {
        assertEquals(30, VideoPollBackoff.intervalSeconds(29, 30));
    }

    @Test
    public void testInterval_doublesPerBaseWindow() {
        assertEquals(60, VideoPollBackoff.intervalSeconds(30, 30));
        assertEquals(120, VideoPollBackoff.intervalSeconds(60, 30));
        assertEquals(240, VideoPollBackoff.intervalSeconds(90, 30));
    }

    @Test
    public void testInterval_clampedTo300() {
        // 30 * 2^4 = 480 → 钳制 300
        assertEquals(300, VideoPollBackoff.intervalSeconds(120, 30));
        assertEquals(300, VideoPollBackoff.intervalSeconds(3000, 30));
    }

    @Test
    public void testInterval_negativeElapsed_returnsBase() {
        assertEquals(30, VideoPollBackoff.intervalSeconds(-100, 30));
    }

    @Test
    public void testInterval_nonPositiveBase_floorToOne() {
        assertEquals(1, VideoPollBackoff.intervalSeconds(0, 0));
        assertEquals(1, VideoPollBackoff.intervalSeconds(0, -5));
    }

    @Test
    public void testInterval_hugeElapsed_noOverflowClampedTo300() {
        // 指数封顶 20，避免 1L<<exponent 溢出；结果仍钳制 300
        assertEquals(300, VideoPollBackoff.intervalSeconds(Long.MAX_VALUE / 2, 30));
    }

    @Test
    public void testNextPollTime_createNow_plusBase() {
        LocalDateTime now = LocalDateTime.of(2026, 11, 15, 10, 0, 0);
        assertEquals(now.plusSeconds(30), VideoPollBackoff.nextPollTime(now, now, 30));
    }

    @Test
    public void testNextPollTime_elapsed120_plus300() {
        LocalDateTime now = LocalDateTime.of(2026, 11, 15, 10, 0, 0);
        LocalDateTime create = now.minusSeconds(120);
        assertEquals(now.plusSeconds(300), VideoPollBackoff.nextPollTime(create, now, 30));
    }

}