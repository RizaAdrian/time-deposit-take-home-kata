package org.ikigaidigital.domain.model;

import java.util.List;

public record TimeDepositPage(List<TimeDepositDetails> items, int limit, Integer nextAfterId) {
}
