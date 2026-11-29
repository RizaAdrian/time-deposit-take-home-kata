package org.ikigaidigital.e2e;

import org.ikigaidigital.TimeDeposit;
import org.ikigaidigital.TimeDepositCalculator;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class UpdateBalancesIT extends EndToEndTest {

    private static final String UPDATE = "/time-deposits/balance-updates";

    // E2E-3: every FR-4 boundary row
    @Test
    void everyStoredBalanceBecomesWhatUpdateBalanceCalculates() {
        Object[][] rows = {
                {"basic", 29}, {"basic", 30}, {"basic", 31},
                {"student", 30}, {"student", 31}, {"student", 364}, {"student", 365}, {"student", 366},
                {"premium", 31}, {"premium", 44}, {"premium", 45}, {"premium", 46},
                {"gold", 100}, {"Basic", 100}};
        List<TimeDeposit> same = new ArrayList<>();
        for (int i = 0; i < rows.length; i++) {
            insertDeposit(i + 1, (String) rows[i][0], (int) rows[i][1], "1234.57");
            same.add(new TimeDeposit(i + 1, (String) rows[i][0], 1234.57, (int) rows[i][1]));
        }
        new TimeDepositCalculator().updateBalance(same);

        HttpResponse<String> response = post(UPDATE);

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(json(response)).isEqualTo(Map.of("updatedCount", rows.length));
        assertThat(storedBalances()).containsExactlyElementsOf(same.stream()
                .map(deposit -> BigDecimal.valueOf(deposit.getBalance()).setScale(2, RoundingMode.HALF_UP))
                .toList());
    }

    // E2E-4
    @Test
    void aSecondUpdateAddsAnotherMonthOnTheNewBalance() {
        insertDeposit(1, "premium", 100, "1200.00");

        post(UPDATE);
        post(UPDATE);

        // 1200.00 + 5.00, then 1205.00 + 5.02
        assertThat(storedBalances()).containsExactly(new BigDecimal("1210.02"));
    }

    // E2E-5
    @Test
    void nothingButTheBalanceChanges() {
        insertDeposit(1, "basic", 100, "1200.00");
        insertWithdrawal(1, 1, "50.00", "2026-01-31");

        post(UPDATE);

        assertThat(json(get("/time-deposits"))).isEqualTo(List.of(
                Map.of("id", 1, "planType", "basic", "balance", 1201.0, "days", 100, "withdrawals",
                        List.of(Map.of("id", 1, "amount", 50.0, "date", "2026-01-31")))));
    }

    // E2E-6
    @Test
    void withNoDepositsNothingIsUpdated() {
        assertThat(json(post(UPDATE))).isEqualTo(Map.of("updatedCount", 0));
    }

    // E2E-7
    @Test
    void aBalanceBeyondFifteenDigitsKeepsItsCents() {
        // an unknown plan earns nothing, so the balance must come back exactly as it was
        insertDeposit(1, "gold", 100, "12345678901234.56");

        assertThat(json(post(UPDATE))).isEqualTo(Map.of("updatedCount", 1));

        assertThat(storedBalances()).containsExactly(new BigDecimal("12345678901234.56"));
    }

    private List<BigDecimal> storedBalances() {
        return jdbcTemplate.queryForList("SELECT \"balance\" FROM \"timeDeposits\" ORDER BY \"id\"", BigDecimal.class);
    }
}
