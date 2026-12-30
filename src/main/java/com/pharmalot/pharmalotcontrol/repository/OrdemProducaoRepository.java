package com.pharmalot.pharmalotcontrol.repository;

import com.pharmalot.pharmalotcontrol.model.OrdemProducao;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.List;

public interface OrdemProducaoRepository extends JpaRepository<OrdemProducao, Long> {

    Optional<OrdemProducao> findByNumeroOp(String numeroOp);
    Optional<OrdemProducao> findByNumeroOpIgnoreCase(String numeroOp);
    List<OrdemProducao> findByLoteIgnoreCaseOrderByNumeroOpAsc(String lote);
}