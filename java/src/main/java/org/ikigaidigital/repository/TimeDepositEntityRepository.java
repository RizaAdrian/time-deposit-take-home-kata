package org.ikigaidigital.repository;

import org.ikigaidigital.entity.TimeDepositEntity;
import org.springframework.data.domain.Limit;
import org.springframework.data.repository.Repository;

import java.util.List;

interface TimeDepositEntityRepository extends Repository<TimeDepositEntity, Integer> {

    // A-1: keyset pagination: unlike an offset, it stays fast deep into the table
    List<TimeDepositEntity> findByIdGreaterThanOrderById(int afterId, Limit limit);
}
