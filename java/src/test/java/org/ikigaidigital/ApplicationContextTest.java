package org.ikigaidigital;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class ApplicationContextTest {

    @Autowired
    private TimeDepositCalculator calculator;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    // without application-test.yml Spring Boot would silently fall back to an H2 in its default mode
    @Test
    void theApplicationStartsAgainstH2InPostgreSqlMode() {
        String mode = jdbcTemplate.queryForObject(
                "SELECT SETTING_VALUE FROM INFORMATION_SCHEMA.SETTINGS WHERE SETTING_NAME = 'MODE'", String.class);

        assertThat(mode).isEqualTo("PostgreSQL");
    }

    @Test
    void theCalculatorBeanHasTheDefaultPlans() {
        List<TimeDeposit> deposits = List.of(
                new TimeDeposit(1, "basic", 1200.00, 100),
                new TimeDeposit(2, "student", 1200.00, 100),
                new TimeDeposit(3, "premium", 1200.00, 100));

        calculator.updateBalance(deposits);

        assertThat(deposits).extracting(TimeDeposit::getBalance).containsExactly(1201.00, 1203.00, 1205.00);
    }
}
