package org.ikigaidigital.repository;

import org.ikigaidigital.entity.WithdrawalEntity;
import org.springframework.data.repository.Repository;

import java.util.Collection;
import java.util.List;

interface WithdrawalEntityRepository extends Repository<WithdrawalEntity, Integer> {

    List<WithdrawalEntity> findByTimeDepositIdInOrderById(Collection<Integer> timeDepositIds);
}
