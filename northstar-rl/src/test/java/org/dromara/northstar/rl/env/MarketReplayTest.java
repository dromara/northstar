package org.dromara.northstar.rl.env;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.dromara.northstar.common.model.core.Bar;
import org.junit.jupiter.api.Test;

class MarketReplayTest {

    private static List<Bar> bars(int n) {
        List<Bar> result = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            int idx = i;
            result.add(Bar.builder()
                    .actionDay(LocalDate.of(2024, 1, 1).plusDays(i))
                    .closePrice(1000 + idx)
                    .build());
        }
        return result;
    }

    @Test
    void sliceAdvancesThenExhausted() {
        MarketReplay replay = new MarketReplay(bars(100));
        replay.locate(50, 20);

        int ok = 0;
        while (replay.advanceBar() != AdvanceResult.EXHAUSTED) {
            ok++;
        }
        assertEquals(20, ok, "切片长度");
        assertEquals(0, replay.barsRemaining());
    }

    @Test
    void sliceStartsAtEpisodeStart() {
        MarketReplay replay = new MarketReplay(bars(30));
        replay.locate(5, 10);
        assertEquals(4, replay.cursor(), "定位后游标落在起点前一根");
        replay.advanceBar();
        assertEquals(5, replay.cursor(), "首根 bar 即 episode 起点");
    }

    @Test
    void episodeTruncatedAtDataEnd() {
        MarketReplay replay = new MarketReplay(bars(15));
        replay.locate(10, 100);
        int ok = 0;
        while (replay.advanceBar() != AdvanceResult.EXHAUSTED) {
            if (replay.cursor() >= 10) {
                ok++;
            }
        }
        assertEquals(5, ok, "超出数据末尾时截断");
    }

    @Test
    void rejectsInvalidSlice() {
        MarketReplay replay = new MarketReplay(bars(10));
        assertThrows(IllegalArgumentException.class, () -> replay.locate(-1, 5));
        assertThrows(IllegalArgumentException.class, () -> replay.locate(10, 5));
        assertThrows(IllegalArgumentException.class, () -> replay.locate(3, 0));
        assertThrows(IllegalArgumentException.class, () -> new MarketReplay(List.of()));
    }

    @Test
    void lowerBoundFindsFirstBarOnOrAfterDate() {
        MarketReplay replay = new MarketReplay(bars(10));
        assertEquals(0, replay.lowerBound(LocalDate.of(2023, 12, 31)));
        assertEquals(5, replay.lowerBound(LocalDate.of(2024, 1, 6)));
        assertEquals(10, replay.lowerBound(LocalDate.of(2024, 2, 1)));
    }
}
