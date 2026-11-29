package org.ikigaidigital.controller;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** One item of the list, with exactly the fields of the contract. */
record TimeDepositResponse(int id, String planType, double balance, int days, List<WithdrawalResponse> withdrawals) {

    record WithdrawalResponse(int id, BigDecimal amount, LocalDate date) {
    }
}
