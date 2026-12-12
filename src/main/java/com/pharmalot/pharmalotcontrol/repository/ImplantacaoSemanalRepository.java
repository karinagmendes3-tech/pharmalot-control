package com.pharmalot.pharmalotcontrol.repository;

import com.pharmalot.pharmalotcontrol.model.ImplantacaoSemanal;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ImplantacaoSemanalRepository extends JpaRepository<ImplantacaoSemanal, Integer> {
    List<ImplantacaoSemanal> findAllByOrderBySemanaAsc();
}
