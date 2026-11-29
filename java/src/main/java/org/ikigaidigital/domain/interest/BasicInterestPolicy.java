package org.ikigaidigital.domain.interest;

import org.ikigaidigital.TimeDeposit;

public class BasicInterestPolicy implements InterestPolicy {

    private static final double ANNUAL_RATE = 0.01;

    @Override
    public boolean appliesTo(TimeDeposit deposit) {
        // Every policy checks the days first, so the plan type of a deposit inside the day limit is never read
        // (a null plan type there does not throw).
        return deposit.getDays() > INTEREST_FREE_DAYS && deposit.getPlanType().equals("basic");
    }

    @Override
    public double monthlyInterest(TimeDeposit deposit) {
        return InterestPolicy.oneMonthOfAnnualRate(deposit.getBalance(), ANNUAL_RATE);
    }
}
