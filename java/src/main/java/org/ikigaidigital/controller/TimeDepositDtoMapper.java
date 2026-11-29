package org.ikigaidigital.controller;

import org.ikigaidigital.TimeDeposit;
import org.ikigaidigital.domain.model.TimeDepositDetails;

/** Keeps the response format out of the domain. */
final class TimeDepositDtoMapper {

    private TimeDepositDtoMapper() {
    }

    static TimeDepositResponse toResponse(TimeDepositDetails details) {
        TimeDeposit deposit = details.deposit();
        return new TimeDepositResponse(
                deposit.getId(), deposit.getPlanType(), deposit.getBalance(), deposit.getDays(),
                details.withdrawals().stream()
                        .map(withdrawal -> new TimeDepositResponse.WithdrawalResponse(
                                withdrawal.id(), withdrawal.amount(), withdrawal.date()))
                        .toList());
    }
}
