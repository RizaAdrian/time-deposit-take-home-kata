package org.ikigaidigital.domain.model;

import org.ikigaidigital.TimeDeposit;

import java.util.List;

public record TimeDepositDetails(TimeDeposit deposit, List<Withdrawal> withdrawals) {
}
