package com.pharmalot.pharmalotcontrol.repository;

import com.pharmalot.pharmalotcontrol.model.HistoricoProducao;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface HistoricoProducaoRepository
        extends JpaRepository<HistoricoProducao, Long> {

    Optional<HistoricoProducao> findFirstByOrdemProducao_NumeroOpIgnoreCaseAndDataProducaoIsNotNullOrderByDataHoraRegistroDescIdDesc(
            String numeroOp);

    List<HistoricoProducao>
    findByOrdemProducaoIdOrderByDataHoraRegistroAsc(Long ordemProducaoId);

    List<HistoricoProducao>
    findAllByOrderByDataHoraRegistroDesc();
}