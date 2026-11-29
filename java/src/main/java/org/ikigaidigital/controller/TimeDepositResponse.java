package org.ikigaidigital.controller;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

record TimeDepositResponse(int id, String planType, double balance, int days, List<WithdrawalResponse> withdrawals) {

    record WithdrawalResponse(int id, BigDecimal amount, LocalDate date) {
    }
}
