package org.ikigaidigital.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;

@Entity
@Table(name = "timeDeposits")
public class TimeDepositEntity {

    @Id
    private Integer id;
    private String planType;
    private int days;
    private BigDecimal balance;

    public Integer getId() {
        return id;
    }

    public String getPlanType() {
        return planType;
    }

    public int getDays() {
        return days;
    }

    public BigDecimal getBalance() {
        return balance;
    }
}
