package org.ikigaidigital;

import org.ikigaidigital.domain.interest.BasicInterestPolicy;
import org.ikigaidigital.domain.interest.InterestPolicy;
import org.ikigaidigital.domain.interest.PremiumInterestPolicy;
import org.ikigaidigital.domain.interest.StudentInterestPolicy;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

public class TimeDepositCalculator {

    private final List<InterestPolicy> policies;

    public TimeDepositCalculator() {
        this(List.of(new BasicInterestPolicy(), new StudentInterestPolicy(), new PremiumInterestPolicy()));
    }

    public TimeDepositCalculator(List<InterestPolicy> policies) {
        this.policies = List.copyOf(policies);
    }

    public void updateBalance(List<TimeDeposit> deposits) {
        for (TimeDeposit deposit : deposits) {
            double interest = roundToCents(monthlyInterest(deposit));
            deposit.setBalance(deposit.getBalance() + interest);
        }
    }

    private double monthlyInterest(TimeDeposit deposit) {
        for (InterestPolicy policy : policies) {
            if (policy.appliesTo(deposit)) {
                return policy.monthlyInterest(deposit);
            }
        }
        return 0;
    }

    private static double roundToCents(double amount) {
        return new BigDecimal(amount).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }
}
