package org.ikigaidigital.repository;

import org.ikigaidigital.TimeDeposit;
import org.ikigaidigital.domain.model.TimeDepositDetails;

import java.util.List;

/** What the application needs from storage, in domain types only. */
public interface TimeDepositRepository {

    /** Up to {@code limit} deposits with an id greater than {@code afterId}, ordered by id, each with its withdrawals ordered by id. */
    List<TimeDepositDetails> findPage(int afterId, int limit);

    /**
     * Like {@link #findPage}, without withdrawals, and locking the rows until the surrounding transaction ends,
     * so that a concurrent update waits instead of overwriting the result.
     */
    List<TimeDeposit> lockChunkAfter(int afterId, int limit);

    /** Stores the balance of each deposit, and nothing else. Call it in the transaction that locked the chunk. */
    void saveBalances(List<TimeDeposit> deposits);
}
