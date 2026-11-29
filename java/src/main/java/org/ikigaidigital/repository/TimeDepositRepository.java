package org.ikigaidigital.repository;

import org.ikigaidigital.TimeDeposit;
import org.ikigaidigital.domain.model.TimeDepositDetails;

import java.util.List;

public interface TimeDepositRepository {

    List<TimeDepositDetails> findPage(int afterId, int limit);

    List<TimeDeposit> lockChunkAfter(int afterId, int limit);

    void saveBalances(List<TimeDeposit> deposits);
}
