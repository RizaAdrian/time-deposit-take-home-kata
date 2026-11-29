package org.ikigaidigital.e2e;

import org.ikigaidigital.TimeDeposit;
import org.ikigaidigital.TimeDepositCalculator;
import org.ikigaidigital.domain.interest.BasicInterestPolicy;
import org.ikigaidigital.domain.interest.InterestPolicy;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.TestPropertySource;

import java.math.BigDecimal;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.LockSupport;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;

/** NFR-11, over several chunks: ten deposits with a chunk size of three. */
@TestPropertySource(properties = "timedeposit.update.chunk-size=3")
@Import(ConcurrencyIT.HookedCalculator.class)
class ConcurrencyIT extends EndToEndTest {

    private static final String UPDATE = "/time-deposits/balance-updates";

    /** Runs while a deposit is being calculated, which is inside the update's transaction. */
    private static volatile Consumer<TimeDeposit> hook = deposit -> { };

    @TestConfiguration(proxyBeanMethods = false)
    static class HookedCalculator {

        @Bean
        @Primary
        TimeDepositCalculator calculatorWithAHook() {
            // never applies, so the real policy after it still decides the interest
            InterestPolicy observer = new InterestPolicy() {
                @Override
                public boolean appliesTo(TimeDeposit deposit) {
                    hook.accept(deposit);
                    return false;
                }

                @Override
                public double monthlyInterest(TimeDeposit deposit) {
                    throw new IllegalStateException("never applies");
                }
            };
            return new TimeDepositCalculator(List.of(observer, new BasicInterestPolicy()));
        }
    }

    @BeforeEach
    void tenDepositsInsertedOutOfIdOrder() {
        // highest id first: only an ordered chunk query walks them exactly once on PostgreSQL
        for (int id = 100; id >= 10; id -= 10) {
            insertDeposit(id, "basic", 100, "1200.00");
        }
    }

    @AfterEach
    void removeTheHook() {
        hook = deposit -> { };
    }

    // C-1
    @Test
    void twoOverlappingUpdatesGiveExactlyTwoMonthsOfInterest() throws Exception {
        CountDownLatch firstRunIsPaused = new CountDownLatch(1);
        CountDownLatch letTheFirstRunFinish = new CountDownLatch(1);
        AtomicBoolean pauseOnce = new AtomicBoolean(true);
        // 40 is in the second chunk: by then the first chunk is written but not committed
        hook = deposit -> {
            if (deposit.getId() == 40 && pauseOnce.compareAndSet(true, false)) {
                firstRunIsPaused.countDown();
                await(letTheFirstRunFinish);
            }
        };

        CompletableFuture<HttpResponse<String>> first = CompletableFuture.supplyAsync(() -> post(UPDATE));
        CompletableFuture<HttpResponse<String>> second;
        try {
            await(firstRunIsPaused);
            second = CompletableFuture.supplyAsync(() -> post(UPDATE));
            // the overlap is forced, not left to timing
            waitUntilASessionWaitsForALock();
        } finally {
            letTheFirstRunFinish.countDown();
        }

        assertThat(json(first.get(30, TimeUnit.SECONDS))).isEqualTo(Map.of("updatedCount", 10));
        assertThat(json(second.get(30, TimeUnit.SECONDS))).isEqualTo(Map.of("updatedCount", 10));
        // 1200.00 + 1.00 + 1.00; a lost update would leave 1201.00
        assertThat(storedBalances()).hasSize(10).containsOnly(new BigDecimal("1202.00"));
    }

    // C-2
    @Test
    void anUpdateThatFailsPartWayChangesNothingAndCanBeRetried() {
        AtomicBoolean failOnce = new AtomicBoolean(true);
        // 50 is in the second chunk, so the first one has already been written when this fails
        hook = deposit -> {
            if (deposit.getId() == 50 && failOnce.compareAndSet(true, false)) {
                throw new IllegalStateException("simulated failure in the middle of a run");
            }
        };

        assertThat(post(UPDATE).statusCode()).isEqualTo(500);
        assertThat(failOnce).as("the simulated failure was reached").isFalse();
        assertThat(storedBalances()).hasSize(10).containsOnly(new BigDecimal("1200.00"));

        assertThat(json(post(UPDATE))).isEqualTo(Map.of("updatedCount", 10));
        assertThat(storedBalances()).containsOnly(new BigDecimal("1201.00"));
    }

    private void waitUntilASessionWaitsForALock() {
        long giveUp = System.nanoTime() + Duration.ofSeconds(20).toNanos();
        while (jdbcTemplate.queryForObject("SELECT count(*) FROM pg_stat_activity "
                + "WHERE datname = current_database() AND wait_event_type = 'Lock'", Integer.class) == 0) {
            assertThat(System.nanoTime()).as("the second update never waited for a lock").isLessThan(giveUp);
            LockSupport.parkNanos(Duration.ofMillis(20).toNanos());
        }
    }

    private static void await(CountDownLatch latch) {
        try {
            assertThat(latch.await(30, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    private List<BigDecimal> storedBalances() {
        return jdbcTemplate.queryForList("SELECT \"balance\" FROM \"timeDeposits\" ORDER BY \"id\"", BigDecimal.class);
    }
}
