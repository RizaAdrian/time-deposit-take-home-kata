package org.ikigaidigital.domain.model;

import org.ikigaidigital.TimeDeposit;

import java.util.List;

/** A deposit with its withdrawals. TimeDeposit is a shared class, so it is wrapped rather than changed. */
public record TimeDepositDetails(TimeDeposit deposit, List<Withdrawal> withdrawals) {
}
