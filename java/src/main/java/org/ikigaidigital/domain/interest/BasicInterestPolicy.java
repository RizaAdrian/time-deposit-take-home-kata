package org.ikigaidigital.domain.interest;

import org.ikigaidigital.TimeDeposit;

public class BasicInterestPolicy implements InterestPolicy {

    private static final double ANNUAL_RATE = 0.01;

    @Override
    public boolean appliesTo(TimeDeposit deposit) {
        return deposit.getDays() > INTEREST_FREE_DAYS && deposit.getPlanType().equals("basic");
    }

    @Override
    public double monthlyInterest(TimeDeposit deposit) {
        return InterestPolicy.oneMonthOfAnnualRate(deposit.getBalance(), ANNUAL_RATE);
    }
}
