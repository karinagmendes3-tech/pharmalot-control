package com.pharmalot.pharmalotcontrol.repository;

import com.pharmalot.pharmalotcontrol.model.RevisaoHistoricoProducao;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import java.util.List;

public interface RevisaoHistoricoProducaoRepository extends JpaRepository<RevisaoHistoricoProducao, Long> {
    @Query("select distinct r.historico.id from RevisaoHistoricoProducao r")
    List<Long> idsComRevisoes();
    List<RevisaoHistoricoProducao> findByHistorico_IdOrderByDataHoraDescIdDesc(Long historicoId);
}
