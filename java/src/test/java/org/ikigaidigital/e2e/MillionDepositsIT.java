package org.ikigaidigital.e2e;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.lang.management.ManagementFactory;
import java.lang.management.MemoryPoolMXBean;
import java.lang.management.MemoryType;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * P-1 (NFR-10): run with "mvn verify -Pperformance", which also limits the heap to 200 MB.
 * One run of the numbers it prints is recorded in .claude/docs/002-scalability.md.
 */
@Tag("performance")
class MillionDepositsIT extends EndToEndTest {

    private static final int DEPOSITS = 1_000_000;

    @Test
    void aMillionDepositsAreEachUpdatedExactlyOnceInASmallHeap() {
        // with a large heap, loading everything at once would pass too, so the test would prove nothing
        assertThat(Runtime.getRuntime().maxMemory() >> 20).as("max heap in MB: run with -Pperformance")
                .isLessThanOrEqualTo(256);
        // a third of each plan, all past their interest-free days: 1.00, 3.00 or 5.00 on 1200.00
        jdbcTemplate.update("""
                INSERT INTO "timeDeposits" ("id", "planType", "days", "balance")
                SELECT n, CASE n % 3 WHEN 0 THEN 'basic' WHEN 1 THEN 'student' ELSE 'premium' END, 100, 1200.00
                FROM generate_series(1, ?) AS n""", DEPOSITS);
        jdbcTemplate.update("""
                INSERT INTO "withdrawals" ("id", "timeDepositId", "amount", "date")
                SELECT n, (n + 1) / 2, 10.00, DATE '2026-01-31' FROM generate_series(1, ?) AS n""", 2 * DEPOSITS);
        jdbcTemplate.execute("ANALYZE");
        heapPools().forEach(MemoryPoolMXBean::resetPeakUsage);

        long started = System.nanoTime();
        HttpResponse<String> response = post("/time-deposits/balance-updates");
        Duration update = Duration.ofNanos(System.nanoTime() - started);
        long peakHeapMb = heapPools().stream().mapToLong(pool -> pool.getPeakUsage().getUsed()).sum() >> 20;

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(json(response)).isEqualTo(Map.of("updatedCount", DEPOSITS));
        assertThat(jdbcTemplate.queryForObject("""
                SELECT count(*) FROM "timeDeposits"
                WHERE "balance" = 1200.00 + CASE "planType" WHEN 'basic' THEN 1 WHEN 'student' THEN 3 ELSE 5 END""",
                Integer.class)).isEqualTo(DEPOSITS);

        started = System.nanoTime();
        HttpResponse<String> page = get("/time-deposits?afterId=900000&limit=1000");
        Duration read = Duration.ofNanos(System.nanoTime() - started);
        assertThat((List<?>) json(page)).hasSize(1000);

        System.out.printf("P-1: updated %,d deposits in %.1f s, peak heap %d MB of %d MB max; "
                        + "a page of 1000 deep in the table took %d ms%n",
                DEPOSITS, update.toMillis() / 1000.0, peakHeapMb, Runtime.getRuntime().maxMemory() >> 20,
                read.toMillis());
    }

    private static List<MemoryPoolMXBean> heapPools() {
        return ManagementFactory.getMemoryPoolMXBeans().stream()
                .filter(pool -> pool.getType() == MemoryType.HEAP)
                .toList();
    }
}
