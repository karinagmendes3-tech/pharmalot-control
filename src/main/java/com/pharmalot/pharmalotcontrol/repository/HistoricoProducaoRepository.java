package com.pharmalot.pharmalotcontrol.repository;

import com.pharmalot.pharmalotcontrol.model.HistoricoProducao;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Optional;

public interface HistoricoProducaoRepository
        extends JpaRepository<HistoricoProducao, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select h from HistoricoProducao h where h.id = :id")
    Optional<HistoricoProducao> bloquearPorId(@Param("id") Long id);

    Optional<HistoricoProducao> findFirstByOrdemProducao_NumeroOpIgnoreCaseAndDataProducaoIsNotNullOrderByDataHoraRegistroDescIdDesc(
            String numeroOp);

    List<HistoricoProducao>
    findByOrdemProducaoIdOrderByDataHoraRegistroAsc(Long ordemProducaoId);

    List<HistoricoProducao>
    findAllByOrderByDataHoraRegistroDesc();
}