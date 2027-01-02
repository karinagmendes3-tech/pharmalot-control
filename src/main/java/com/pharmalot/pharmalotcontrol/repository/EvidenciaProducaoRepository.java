package com.pharmalot.pharmalotcontrol.repository;

import com.pharmalot.pharmalotcontrol.model.EvidenciaProducao;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface EvidenciaProducaoRepository extends JpaRepository<EvidenciaProducao, Long> {
    @Query("select e.historico.id from EvidenciaProducao e")
    List<Long> idsComEvidencia();

    Optional<EvidenciaProducao> findByHistorico_Id(Long historicoId);
}
