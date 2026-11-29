package org.ikigaidigital.domain.model;

import java.util.List;

/**
 * One page of deposits.
 *
 * @param limit       the limit that was applied, which can be lower than the one requested
 * @param nextAfterId where the next page starts, or {@code null} when this page was not full
 */
public record TimeDepositPage(List<TimeDepositDetails> items, int limit, Integer nextAfterId) {
}
