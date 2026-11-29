package org.ikigaidigital.service;

import org.ikigaidigital.TimeDeposit;
import org.ikigaidigital.domain.model.TimeDepositDetails;
import org.ikigaidigital.repository.TimeDepositRepository;

import java.util.ArrayList;
import java.util.List;
import java.util.NavigableMap;
import java.util.TreeMap;

/** Stores copies, so that a balance changes only if the service really saves it. */
class InMemoryTimeDepositRepository implements TimeDepositRepository {

    private final NavigableMap<Integer, TimeDeposit> rows = new TreeMap<>();

    final List<Integer> savedChunkSizes = new ArrayList<>();
    int largestRequestedChunk;

    void add(TimeDeposit deposit) {
        rows.put(deposit.getId(), copy(deposit));
    }

    List<Double> balances() {
        return rows.values().stream().map(TimeDeposit::getBalance).toList();
    }

    @Override
    public List<TimeDepositDetails> findPage(int afterId, int limit) {
        return after(afterId, limit).stream().map(deposit -> new TimeDepositDetails(deposit, List.of())).toList();
    }

    @Override
    public List<TimeDeposit> lockChunkAfter(int afterId, int limit) {
        largestRequestedChunk = Math.max(largestRequestedChunk, limit);
        return after(afterId, limit);
    }

    @Override
    public void saveBalances(List<TimeDeposit> deposits) {
        savedChunkSizes.add(deposits.size());
        deposits.forEach(deposit -> rows.get(deposit.getId()).setBalance(deposit.getBalance()));
    }

    private List<TimeDeposit> after(int afterId, int limit) {
        return rows.tailMap(afterId, false).values().stream().limit(limit).map(this::copy).toList();
    }

    private TimeDeposit copy(TimeDeposit deposit) {
        return new TimeDeposit(deposit.getId(), deposit.getPlanType(), deposit.getBalance(), deposit.getDays());
    }
}
