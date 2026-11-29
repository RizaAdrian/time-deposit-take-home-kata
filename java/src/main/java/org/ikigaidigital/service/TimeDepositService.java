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

    public TimeDepositPage getPage(int afterId, Integer limit) {
        int effectiveLimit = limit == null ? DEFAULT_PAGE_SIZE : Math.min(limit, MAX_PAGE_SIZE);
        List<TimeDepositDetails> items = repository.findPage(afterId, effectiveLimit);
        Integer nextAfterId = items.size() == effectiveLimit ? items.get(items.size() - 1).deposit().getId() : null;
        return new TimeDepositPage(items, effectiveLimit, nextAfterId);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public int updateAllBalances() {
        int updated = 0;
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
