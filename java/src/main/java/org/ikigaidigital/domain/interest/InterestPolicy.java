package org.ikigaidigital.domain.interest;

import org.ikigaidigital.TimeDeposit;

/**
 * The interest rule of one plan. A new plan is a new implementation, added to the calculator's list.
 * Implementations must be stateless, so that one instance can be shared between threads.
 */
public interface InterestPolicy {

    /** The README's "no interest for the first 30 days": a deposit earns from the day after. */
    int INTEREST_FREE_DAYS = 30;

    /** Whether this deposit earns interest under this policy, including the plan's day limits. */
    boolean appliesTo(TimeDeposit deposit);

    /** One month of interest, not yet rounded. Only meaningful when {@link #appliesTo} is true. */
    double monthlyInterest(TimeDeposit deposit);

    // The order "balance * rate / 12" in double is part of the behavior: reordering it changes some balances.
    static double oneMonthOfAnnualRate(double balance, double annualRate) {
        return balance * annualRate / 12;
    }
}
