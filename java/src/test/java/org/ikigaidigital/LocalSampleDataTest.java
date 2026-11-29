package org.ikigaidigital;

import org.ikigaidigital.domain.model.TimeDepositDetails;
import org.ikigaidigital.service.TimeDepositService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties =
        "spring.datasource.url=jdbc:h2:mem:localsample;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1")
@ActiveProfiles({"local", "test"})
class LocalSampleDataTest {

    @Autowired
    private TimeDepositService service;

    @Test
    void theSampleDepositsShowEveryInterestRuleOnOneUpdate() {
        assertThat(balances()).containsExactly(10000.00, 5000.00, 5000.00, 20000.00, 20000.00, 1000.00);

        service.updateAllBalances();

        assertThat(balances()).containsExactly(10008.33, 5012.50, 5000.00, 20000.00, 20083.33, 1000.00);
        assertThat(page()).extracting(details -> details.withdrawals().size()).containsExactly(2, 0, 0, 0, 1, 0);
    }

    private List<Double> balances() {
        return page().stream().map(details -> details.deposit().getBalance()).toList();
    }

    private List<TimeDepositDetails> page() {
        return service.getPage(0, null).items();
    }
}
