package org.ikigaidigital.service;

import org.ikigaidigital.TimeDeposit;
import org.ikigaidigital.TimeDepositCalculator;
import org.ikigaidigital.domain.model.TimeDepositPage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

class TimeDepositServiceTest {

    private final InMemoryTimeDepositRepository repository = new InMemoryTimeDepositRepository();

    // the real calculator: these tests check the balances that end up stored
    private final TimeDepositService service = new TimeDepositService(repository, new TimeDepositCalculator(), 3);

    @Test
    void everyDepositGetsExactlyOneMonthOfInterestInChunks() {
        store(10);

        int updated = service.updateAllBalances();

        assertThat(updated).isEqualTo(10);
        assertThat(repository.balances()).hasSize(10).containsOnly(1201.00);
        // the one place where how the repository is used matters: it is what keeps memory flat
        assertThat(repository.savedChunkSizes).containsExactly(3, 3, 3, 1);
        assertThat(repository.largestRequestedChunk).isEqualTo(3);
    }

    @Test
    void aTotalThatIsAnExactMultipleOfTheChunkSizeIsUpdatedOnce() {
        store(6);

        assertThat(service.updateAllBalances()).isEqualTo(6);
        assertThat(repository.balances()).containsOnly(1201.00);
        assertThat(repository.savedChunkSizes).containsExactly(3, 3);
    }

    @Test
    void updatingWithNoDepositsChangesNothing() {
        assertThat(service.updateAllBalances()).isZero();
        assertThat(repository.savedChunkSizes).isEmpty();
    }

    @Test
    void aPageHoldsOneHundredDepositsWhenNoLimitIsGiven() {
        store(150);

        TimeDepositPage page = service.getPage(0, null);

        assertThat(page.limit()).isEqualTo(100);
        assertThat(page.items()).hasSize(100);
        assertThat(page.nextAfterId()).isEqualTo(1000);
    }

    @ParameterizedTest(name = "requested {0} gives {1}")
    @CsvSource({"999, 999", "1000, 1000", "1001, 1000", "5000, 1000"})
    void theLimitIsCappedAtOneThousand(int requested, int effective) {
        store(1001);

        TimeDepositPage page = service.getPage(0, requested);

        assertThat(page.limit()).isEqualTo(effective);
        assertThat(page.items()).hasSize(effective);
        // a capped page is still a full page, so it must lead on to the rest
        assertThat(page.nextAfterId()).isEqualTo(effective * 10);
    }

    @Test
    void aPageStartsAfterTheGivenId() {
        store(5);

        TimeDepositPage page = service.getPage(20, 2);

        assertThat(page.items()).extracting(details -> details.deposit().getId()).containsExactly(30, 40);
        // the id of the last deposit returned, not a count of rows
        assertThat(page.nextAfterId()).isEqualTo(40);
    }

    @ParameterizedTest(name = "{0} deposits, limit 3: next is {1}")
    @CsvSource(nullValues = "none", value = {"0, none", "2, none", "3, 30", "4, 30"})
    void onlyAFullPagePointsToANextOne(int deposits, Integer next) {
        store(deposits);

        assertThat(service.getPage(0, 3).nextAfterId()).isEqualTo(next);
    }

    // ids 10, 20, 30, ...: real ids have gaps, so an id must never be mistaken for a row count
    private void store(int count) {
        IntStream.rangeClosed(1, count)
                .forEach(n -> repository.add(new TimeDeposit(n * 10, "basic", 1200.00, 100)));
    }
}
