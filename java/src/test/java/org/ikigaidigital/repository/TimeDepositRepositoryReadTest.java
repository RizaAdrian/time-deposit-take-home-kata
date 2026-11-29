package org.ikigaidigital.repository;

import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.ikigaidigital.TimeDeposit;
import org.ikigaidigital.domain.model.TimeDepositDetails;
import org.ikigaidigital.domain.model.Withdrawal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

@DataJpaTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
// keep the datasource of the test profile (H2 in PostgreSQL mode) instead of a replacement
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
@Import(TimeDepositRepositoryDao.class)
@Sql("/fixtures/deposits-with-withdrawals.sql")
class TimeDepositRepositoryReadTest {

    @Autowired
    private TimeDepositRepository repository;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    private Statistics statistics;

    @BeforeEach
    void resetStatistics() {
        statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();
    }

    @Test
    void aPageStartsAfterTheGivenIdAndIsOrderedByIdUpToTheLimit() {
        assertThat(idsOf(repository.findPage(0, 3))).containsExactly(10, 20, 30);
        assertThat(idsOf(repository.findPage(10, 2))).containsExactly(20, 30);
        assertThat(idsOf(repository.findPage(30, 3))).containsExactly(40);
    }

    @Test
    void aDepositCarriesItsStoredValues() {
        assertThat(repository.findPage(0, 2)).extracting(TimeDepositDetails::deposit)
                .extracting(TimeDeposit::getId, TimeDeposit::getPlanType, TimeDeposit::getDays, TimeDeposit::getBalance)
                .containsExactly(
                        tuple(10, "basic", 45, 1234567.89),
                        tuple(20, "student", 200, 200.00));
    }

    @Test
    void eachDepositGetsOnlyItsOwnWithdrawalsOrderedByIdOrAnEmptyList() {
        List<TimeDepositDetails> page = repository.findPage(0, 3);

        assertThat(page.get(0).withdrawals())
                .extracting(Withdrawal::id, Withdrawal::timeDepositId, Withdrawal::amount, Withdrawal::date)
                .containsExactly(
                        tuple(1, 10, new BigDecimal("1.00"), LocalDate.of(2026, 1, 31)),
                        tuple(2, 10, new BigDecimal("5.25"), LocalDate.of(2026, 2, 15)));
        assertThat(page.get(1).withdrawals()).isEmpty();
        assertThat(page.get(2).withdrawals()).extracting(Withdrawal::id).containsExactly(3);
    }

    @Test
    void aPageTakesTwoStatementsHoweverManyDepositsItHolds() {
        repository.findPage(0, 4);

        assertThat(statistics.getPrepareStatementCount()).isEqualTo(2);
    }

    @Test
    void anEmptyPageDoesNotAskForWithdrawals() {
        assertThat(repository.findPage(40, 10)).isEmpty();

        assertThat(statistics.getPrepareStatementCount()).isEqualTo(1);
    }

    // two statements are not enough: the withdrawals query must also be limited to the page's deposits
    @Test
    void aPageLoadsOnlyItsOwnRows() {
        repository.findPage(0, 1);

        // deposit 10 and its two withdrawals
        assertThat(statistics.getEntityLoadCount()).isEqualTo(3);
    }

    private static List<Integer> idsOf(List<TimeDepositDetails> page) {
        return page.stream().map(details -> details.deposit().getId()).toList();
    }
}
