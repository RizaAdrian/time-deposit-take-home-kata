package org.ikigaidigital.service;

import org.ikigaidigital.TimeDeposit;
import org.ikigaidigital.TimeDepositCalculator;
import org.ikigaidigital.domain.model.TimeDepositDetails;
import org.ikigaidigital.domain.model.TimeDepositPage;
import org.ikigaidigital.repository.TimeDepositRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class TimeDepositService {

    // A-1: "all deposits" is served in pages, because millions of them don't fit in one response
    private static final int DEFAULT_PAGE_SIZE = 100;
    private static final int MAX_PAGE_SIZE = 1000;

    private final TimeDepositRepository repository;
    private final TimeDepositCalculator calculator;
    private final int chunkSize;

    public TimeDepositService(TimeDepositRepository repository, TimeDepositCalculator calculator,
                              @Value("${timedeposit.update.chunk-size:1000}") int chunkSize) {
        this.repository = repository;
        this.calculator = calculator;
        this.chunkSize = chunkSize;
    }

    /**
     * @param afterId only deposits with a greater id; 0 for the first page
     * @param limit   page size, or {@code null} for the default
     */
    public TimeDepositPage getPage(int afterId, Integer limit) {
        int effectiveLimit = limit == null ? DEFAULT_PAGE_SIZE : Math.min(limit, MAX_PAGE_SIZE);
        List<TimeDepositDetails> items = repository.findPage(afterId, effectiveLimit);
        Integer nextAfterId = items.size() == effectiveLimit ? items.get(items.size() - 1).deposit().getId() : null;
        return new TimeDepositPage(items, effectiveLimit, nextAfterId);
    }

    /**
     * Adds one month of interest to every deposit, holding only one chunk in memory at a time.
     * A-3: withdrawals play no part, as in the existing calculation.
     * A-8: one transaction on one thread, so a failed run changes nothing.
     *
     * @return how many deposits were updated
     */
    // READ_COMMITTED lets a concurrent run wait for the row locks and then continue from the committed balances
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public int updateAllBalances() {
        int updated = 0;
        // A-5: ids assigned by the database are positive, so 0 is before the first one
        List<TimeDeposit> chunk = repository.lockChunkAfter(0, chunkSize);
        while (!chunk.isEmpty()) {
            calculator.updateBalance(chunk);
            repository.saveBalances(chunk);
            updated += chunk.size();
            chunk = repository.lockChunkAfter(chunk.get(chunk.size() - 1).getId(), chunkSize);
        }
        return updated;
    }
}
