package org.ikigaidigital;

import org.ikigaidigital.domain.interest.BasicInterestPolicy;
import org.ikigaidigital.domain.interest.InterestPolicy;
import org.ikigaidigital.domain.interest.PremiumInterestPolicy;
import org.ikigaidigital.domain.interest.StudentInterestPolicy;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class TimeDepositCalculatorExtensibilityTest {

    @Test
    void aNewPlanIsAddedWithoutChangingTheExistingOnes() {
        TimeDepositCalculator calculator = new TimeDepositCalculator(List.of(
                flatPolicy("gold", 2.125),
                new BasicInterestPolicy(), new StudentInterestPolicy(), new PremiumInterestPolicy()));
        List<TimeDeposit> deposits = List.of(
                new TimeDeposit(1, "gold", 1200.00, 100),
                new TimeDeposit(2, "basic", 1200.00, 100),
                new TimeDeposit(3, "student", 1200.00, 100),
                new TimeDeposit(4, "premium", 1200.00, 100));

        calculator.updateBalance(deposits);

        assertThat(deposits).extracting(TimeDeposit::getBalance)
                .containsExactly(1202.13, 1201.00, 1203.00, 1205.00);
    }

    @Test
    void onlyTheFirstApplicablePolicyPaysInterest() {
        TimeDepositCalculator calculator = new TimeDepositCalculator(List.of(
                flatPolicy("basic", 7.00), new BasicInterestPolicy()));
        TimeDeposit deposit = new TimeDeposit(1, "basic", 1200.00, 100);

        calculator.updateBalance(List.of(deposit));

        assertThat(deposit.getBalance()).isEqualTo(1207.00);
    }

    @Test
    void changingThePassedListAfterwardsDoesNotChangeTheCalculator() {
        List<InterestPolicy> policies = new ArrayList<>(List.of(new BasicInterestPolicy()));
        TimeDepositCalculator calculator = new TimeDepositCalculator(policies);
        policies.clear();
        TimeDeposit deposit = new TimeDeposit(1, "basic", 1200.00, 100);

        calculator.updateBalance(List.of(deposit));

        assertThat(deposit.getBalance()).isEqualTo(1201.00);
    }

    private static InterestPolicy flatPolicy(String planType, double interest) {
        return new InterestPolicy() {
            @Override
            public boolean appliesTo(TimeDeposit deposit) {
                return deposit.getPlanType().equals(planType);
            }

            @Override
            public double monthlyInterest(TimeDeposit deposit) {
                return interest;
            }
        };
    }
}
