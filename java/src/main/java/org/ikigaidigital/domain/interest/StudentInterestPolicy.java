package org.ikigaidigital.domain.interest;

import org.ikigaidigital.TimeDeposit;

public class StudentInterestPolicy implements InterestPolicy {

    private static final double ANNUAL_RATE = 0.03;
    private static final int FIRST_DAY_WITHOUT_INTEREST = 366;

    @Override
    public boolean appliesTo(TimeDeposit deposit) {
        // A-7: day 365 still earns, although the README says "no interest after 1 year".
        // The README also says the existing calculation is correct, so its limit is kept.
        return deposit.getDays() > INTEREST_FREE_DAYS && deposit.getDays() < FIRST_DAY_WITHOUT_INTEREST
                && deposit.getPlanType().equals("student");
    }

    @Override
    public double monthlyInterest(TimeDeposit deposit) {
        return InterestPolicy.oneMonthOfAnnualRate(deposit.getBalance(), ANNUAL_RATE);
    }
}
