package org.ikigaidigital.repository;

import net.ttddyy.dsproxy.support.ProxyDataSourceBuilder;
import org.ikigaidigital.TimeDeposit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;

import javax.sql.DataSource;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
@Import({TimeDepositRepositoryDao.class, TimeDepositRepositoryWriteTest.RecordingDataSource.class})
@Sql("/fixtures/deposits-with-withdrawals.sql")
class TimeDepositRepositoryWriteTest {

    /** One JDBC execution of an UPDATE: whether it was a batch, and how many rows it carried. */
    record Update(boolean batch, int rows) {
    }

    static final List<Update> UPDATES = new ArrayList<>();

    @TestConfiguration
    static class RecordingDataSource {

        @Bean
        static BeanPostProcessor recordUpdates() {
            return new BeanPostProcessor() {
                @Override
                public Object postProcessAfterInitialization(Object bean, String name) {
                    if (!(bean instanceof DataSource dataSource)) {
                        return bean;
                    }
                    return ProxyDataSourceBuilder.create(dataSource)
                            .afterQuery((execution, queries) -> {
                                if (queries.get(0).getQuery().startsWith("UPDATE")) {
                                    UPDATES.add(new Update(execution.isBatch(), execution.getBatchSize()));
                                }
                            })
                            .build();
                }
            };
        }
    }

    @Autowired
    private TimeDepositRepository repository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void forgetEarlierUpdates() {
        UPDATES.clear();
    }

    @Test
    void aChunkHoldsTheDepositsAfterTheGivenIdInIdOrderUpToTheLimit() {
        assertThat(repository.lockChunkAfter(0, 3)).extracting(TimeDeposit::getId).containsExactly(10, 20, 30);
        assertThat(repository.lockChunkAfter(30, 3)).extracting(TimeDeposit::getId).containsExactly(40);
        assertThat(repository.lockChunkAfter(40, 3)).isEmpty();
    }

    @Test
    void aChunkCarriesTheStoredValues() {
        assertThat(repository.lockChunkAfter(0, 2))
                .extracting(TimeDeposit::getId, TimeDeposit::getPlanType, TimeDeposit::getDays, TimeDeposit::getBalance)
                .containsExactly(
                        tuple(10, "basic", 45, 1234567.89),
                        tuple(20, "student", 200, 200.00));
    }

    @Test
    void savingStoresBalancesInCentsAndChangesNothingElse() {
        repository.saveBalances(List.of(
                // floating-point noise, as updateBalance leaves it
                new TimeDeposit(10, "ignored", 6.029999999999999, 0),
                // half a cent rounds up, going by the decimal digits shown, not the exact binary value
                new TimeDeposit(20, "ignored", 1.005, 0),
                // more than 15 significant digits: bound as a raw double, PostgreSQL would store ...234.60
                new TimeDeposit(30, "ignored", 12345678901234.56, 0)));

        assertThat(jdbcTemplate.query(
                "SELECT \"id\", \"planType\", \"days\", \"balance\" FROM \"timeDeposits\" ORDER BY \"id\"",
                (row, index) -> row.getInt(1) + " " + row.getString(2) + " " + row.getInt(3) + " " + row.getString(4)))
                .containsExactly(
                        "10 basic 45 6.03",
                        "20 student 200 1.01",
                        "30 premium 100 12345678901234.56",
                        "40 basic 5 400.00");
    }

    @Test
    void aChunkIsSavedAsOneBatchNotOneStatementPerDeposit() {
        repository.saveBalances(repository.lockChunkAfter(0, 3));

        assertThat(UPDATES).containsExactly(new Update(true, 3));
    }
}
