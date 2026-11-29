package org.ikigaidigital.repository;

import org.ikigaidigital.entity.TimeDepositEntity;
import org.springframework.data.domain.Limit;
import org.springframework.data.repository.Repository;

import java.util.List;

interface TimeDepositEntityRepository extends Repository<TimeDepositEntity, Integer> {

    List<TimeDepositEntity> findByIdGreaterThanOrderById(int afterId, Limit limit);
}
