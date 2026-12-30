package com.pharmalot.pharmalotcontrol;
import org.junit.jupiter.api.Test;
class MelhoriasTest {
    @Test void regrasDeProducaoEIndicadores() { CenariosMelhorias.executar(); }
    @Test void paginasThymeleaf() { CenariosPaginas.executar(); }
}
