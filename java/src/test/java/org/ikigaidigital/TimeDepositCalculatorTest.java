package org.ikigaidigital;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Characterization tests: they pin what updateBalance does today, so a refactor can't change it.
 * Expected balances are literals compared exactly, because rounding behavior is part of what is pinned.
 * A balance of 1200.00 earns a monthly 1.00 (basic), 3.00 (student) or 5.00 (premium).
 */
class TimeDepositCalculatorTest {

    private final TimeDepositCalculator calculator = new TimeDepositCalculator();

    @ParameterizedTest(name = "day {0}: {1}")
    @CsvSource({"29, 1200.00", "30, 1200.00", "31, 1201.00", "1000, 1201.00"})
    void basicEarnsInterestFromDay31WithNoEndDate(int days, double expected) {
        assertThat(balanceAfterUpdate("basic", 1200.00, days)).isEqualTo(expected);
    }

    // A-7: day 365 still earns, although the README says "no interest after 1 year"; the existing code is kept
    @ParameterizedTest(name = "day {0}: {1}")
    @CsvSource({"30, 1200.00", "31, 1203.00", "364, 1203.00", "365, 1203.00", "366, 1200.00", "367, 1200.00", "1000, 1200.00"})
    void studentEarnsInterestFromDay31ThroughDay365(int days, double expected) {
        assertThat(balanceAfterUpdate("student", 1200.00, days)).isEqualTo(expected);
    }

    @ParameterizedTest(name = "day {0}: {1}")
    @CsvSource({"31, 1200.00", "44, 1200.00", "45, 1200.00", "46, 1205.00", "1000, 1205.00"})
    void premiumEarnsInterestFromDay46WithNoEndDate(int days, double expected) {
        assertThat(balanceAfterUpdate("premium", 1200.00, days)).isEqualTo(expected);
    }

    @ParameterizedTest(name = "plan \"{0}\"")
    @CsvSource({"gold", "Basic", "Student", "Premium", "' basic'"})
    void unknownOrWronglyCasedPlanEarnsNothing(String planType) {
        assertThat(balanceAfterUpdate(planType, 1200.00, 100)).isEqualTo(1200.00);
    }

    @ParameterizedTest(name = "{0} becomes {1}")
    @CsvSource({
            // interest 0.015 is held in a double as slightly less, so it rounds down (exact decimals give 18.02)
            "18.00, 18.01",
            // interest 0.125 is exact in binary, so this separates HALF_UP from HALF_EVEN and truncation
            "150.00, 150.13"
    })
    void interestIsRoundedHalfUpFromItsDoubleValue(double balance, double expected) {
        assertThat(balanceAfterUpdate("basic", balance, 100)).isEqualTo(expected);
    }

    // Each balance gives another result under a plausible rewrite: first three rows for "balance * (rate / 12)",
    // "balance / 12 * rate" or exact BigDecimal math; last three for "balance * percent / 100 / 12"
    @ParameterizedTest(name = "{0}: {1} becomes {2}")
    @CsvSource({
            "basic, 30.00, 30.02", "student, 10.00, 10.02", "premium, 162.00, 162.67",
            "basic, 114.00, 114.1", "student, 22.00, 22.05", "premium, 3.60, 3.62"
    })
    void interestIsCalculatedAsBalanceTimesRateThenDividedBy12InDouble(String planType, double balance, double expected) {
        assertThat(balanceAfterUpdate(planType, balance, 100)).isEqualTo(expected);
    }

    @Test
    void interestIsAddedToTheBalanceInDoubleArithmetic() {
        // the floating-point noise is current behavior: adding as BigDecimal would give 6.03
        assertThat(balanceAfterUpdate("basic", 6.02, 100)).isEqualTo(6.029999999999999);
    }

    @Test
    void onlyTheInterestIsRoundedNotTheBalance() {
        assertThat(balanceAfterUpdate("basic", 1200.005, 100)).isEqualTo(1201.005);
    }

    @Test
    void eachDepositInTheListIsUpdatedInPlaceFromItsOwnValues() {
        // a non-earning deposit follows an earning one, so interest carried between iterations would show
        List<TimeDeposit> deposits = List.of(
                new TimeDeposit(1, "premium", 1200.00, 100),
                new TimeDeposit(2, "gold", 1200.00, 100),
                new TimeDeposit(3, "student", 2400.00, 100),
                new TimeDeposit(4, "basic", 1200.00, 10));

        calculator.updateBalance(deposits);

        assertThat(deposits).extracting(TimeDeposit::getBalance)
                .containsExactly(1205.00, 1200.00, 2406.00, 1200.00);
    }

    private double balanceAfterUpdate(String planType, double balance, int days) {
        TimeDeposit deposit = new TimeDeposit(1, planType, balance, days);
        calculator.updateBalance(List.of(deposit));
        return deposit.getBalance();
    }
}
