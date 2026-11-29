package org.ikigaidigital.repository;

import org.ikigaidigital.TimeDeposit;
import org.ikigaidigital.domain.model.TimeDepositDetails;
import org.ikigaidigital.domain.model.Withdrawal;
import org.ikigaidigital.entity.TimeDepositEntity;
import org.ikigaidigital.entity.WithdrawalEntity;
import org.springframework.data.domain.Limit;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Pages are read with JPA. The balance update uses JDBC, so that no persistence context grows with the table. */
@Repository
class TimeDepositRepositoryDao implements TimeDepositRepository {

    private static final String LOCK_CHUNK = """
            SELECT "id", "planType", "days", "balance" FROM "timeDeposits"
            WHERE "id" > :afterId ORDER BY "id" LIMIT :limit FOR UPDATE""";

    private static final String SAVE_BALANCE = """
            UPDATE "timeDeposits" SET "balance" = :balance WHERE "id" = :id""";

    private final TimeDepositEntityRepository timeDeposits;
    private final WithdrawalEntityRepository withdrawals;
    private final NamedParameterJdbcTemplate jdbc;

    TimeDepositRepositoryDao(TimeDepositEntityRepository timeDeposits, WithdrawalEntityRepository withdrawals,
                             NamedParameterJdbcTemplate jdbc) {
        this.timeDeposits = timeDeposits;
        this.withdrawals = withdrawals;
        this.jdbc = jdbc;
    }

    @Override
    public List<TimeDepositDetails> findPage(int afterId, int limit) {
        List<TimeDepositEntity> page = timeDeposits.findByIdGreaterThanOrderById(afterId, Limit.of(limit));
        if (page.isEmpty()) {
            return List.of();
        }
        Map<Integer, List<Withdrawal>> withdrawalsByDeposit = withdrawalsOf(page);
        return page.stream()
                .map(entity -> new TimeDepositDetails(
                        toDomain(entity), withdrawalsByDeposit.getOrDefault(entity.getId(), List.of())))
                .toList();
    }

    @Override
    public List<TimeDeposit> lockChunkAfter(int afterId, int limit) {
        return jdbc.query(LOCK_CHUNK,
                new MapSqlParameterSource("afterId", afterId).addValue("limit", limit),
                (row, index) -> new TimeDeposit(
                        row.getInt("id"), row.getString("planType"), row.getDouble("balance"), row.getInt("days")));
    }

    @Override
    public void saveBalances(List<TimeDeposit> deposits) {
        SqlParameterSource[] rows = deposits.stream()
                .map(deposit -> new MapSqlParameterSource("id", deposit.getId())
                        .addValue("balance", toCents(deposit.getBalance())))
                .toArray(SqlParameterSource[]::new);
        jdbc.batchUpdate(SAVE_BALANCE, rows);
    }

    // A-4: the stored balance has 2 decimals and the interest added to it was rounded to 2 decimals,
    // so rounding the sum here only removes the noise of double arithmetic (6.029999999999999 becomes 6.03).
    // Binding the double itself is not equivalent: PostgreSQL keeps only about 15 significant digits of it.
    private static BigDecimal toCents(double balance) {
        return BigDecimal.valueOf(balance).setScale(2, RoundingMode.HALF_UP);
    }

    // one query for the whole page, so the number of statements doesn't grow with the page size.
    // A-9: each deposit has few withdrawals, so a page's withdrawals fit comfortably in memory.
    private Map<Integer, List<Withdrawal>> withdrawalsOf(List<TimeDepositEntity> page) {
        List<Integer> ids = page.stream().map(TimeDepositEntity::getId).toList();
        return withdrawals.findByTimeDepositIdInOrderById(ids).stream()
                .map(TimeDepositRepositoryDao::toDomain)
                .collect(Collectors.groupingBy(Withdrawal::timeDepositId));
    }

    private static TimeDeposit toDomain(TimeDepositEntity entity) {
        // A-4: TimeDeposit keeps its Double balance; the column is NUMERIC(19, 2)
        return new TimeDeposit(
                entity.getId(), entity.getPlanType(), entity.getBalance().doubleValue(), entity.getDays());
    }

    private static Withdrawal toDomain(WithdrawalEntity entity) {
        return new Withdrawal(entity.getId(), entity.getTimeDepositId(), entity.getAmount(), entity.getDate());
    }
}
