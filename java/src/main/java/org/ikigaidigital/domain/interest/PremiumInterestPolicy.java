package org.ikigaidigital.domain.interest;

import org.ikigaidigital.TimeDeposit;

public class PremiumInterestPolicy implements InterestPolicy {

    private static final double ANNUAL_RATE = 0.05;
    // longer than the general INTEREST_FREE_DAYS, which it therefore also satisfies
    private static final int PREMIUM_INTEREST_FREE_DAYS = 45;

    @Override
    public boolean appliesTo(TimeDeposit deposit) {
        return deposit.getDays() > PREMIUM_INTEREST_FREE_DAYS && deposit.getPlanType().equals("premium");
    }

    @Override
    public double monthlyInterest(TimeDeposit deposit) {
        return InterestPolicy.oneMonthOfAnnualRate(deposit.getBalance(), ANNUAL_RATE);
    }
}
