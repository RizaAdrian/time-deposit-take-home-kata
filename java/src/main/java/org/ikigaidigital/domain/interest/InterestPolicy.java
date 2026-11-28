package org.ikigaidigital.domain.interest;

import org.ikigaidigital.TimeDeposit;

public interface InterestPolicy {

    int INTEREST_FREE_DAYS = 30;

    boolean appliesTo(TimeDeposit deposit);

    double monthlyInterest(TimeDeposit deposit);

    static double oneMonthOfAnnualRate(double balance, double annualRate) {
        return balance * annualRate / 12;
    }
}
