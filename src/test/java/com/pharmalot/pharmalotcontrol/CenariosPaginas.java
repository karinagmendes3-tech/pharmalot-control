package com.pharmalot.pharmalotcontrol;
import java.util.*;
import java.time.*;
import org.thymeleaf.context.*;
import org.thymeleaf.linkbuilder.StandardLinkBuilder;
import org.thymeleaf.templateresolver.FileTemplateResolver;
import org.thymeleaf.spring6.SpringTemplateEngine;
import com.pharmalot.pharmalotcontrol.model.*;
import com.pharmalot.pharmalotcontrol.service.IndicadoresProjetoService;
public final class CenariosPaginas {
 public static void main(String[] args) { executar(); }
 public static void executar() {
  var engine=new SpringTemplateEngine();
  var resolver=new FileTemplateResolver();
  resolver.setPrefix("src/main/resources/templates/");
  resolver.setSuffix(".html");resolver.setTemplateMode("HTML");resolver.setCharacterEncoding("UTF-8");
  engine.setTemplateResolver(resolver);
  engine.setLinkBuilder(new StandardLinkBuilder(){
   @Override protected String computeContextPath(IExpressionContext context,String base,Map<String,Object> parameters){return "";}
  });
  var c=new Context(Locale.forLanguageTag("pt-BR"));
  c.setVariable("administrador",true);
  c.setVariable("etapas",OpcoesProducao.ETAPAS); c.setVariable("statusProcessos",OpcoesProducao.STATUS);
  c.setVariable("statusOrdens",OpcoesProducao.STATUS_OP); c.setVariable("motivos",OpcoesProducao.MOTIVOS);
  c.setVariable("hoje",OpcoesProducao.hoje());
  c.setVariable("inicioProjeto",SemanaProjeto.INICIO);
  c.setVariable("semanasFiltro",SemanaProjeto.periodos());
  var ordem=new OrdemProducao();
  c.setVariable("ordem",ordem);
  engine.process("producao",c); System.out.println("producao inicial OK");
  ordem.setNumeroOp("200"); ordem.setLote("001"); ordem.setCodigoProduto("3"); ordem.setDescricaoProduto("Produto teste");
  c.setVariable("encontrada",true); c.setVariable("statusSelecionado","Interrompido"); c.setVariable("motivoSelecionado","ERRO NO SISTEMA");
  String html=engine.process("producao",c); if(!html.contains("readonly") || !html.contains("id=\"anexarEvidencia\"") || !html.contains("name=\"fotoEvidencia\""))throw new AssertionError();
  System.out.println("producao encontrada OK");
  c.setVariable("historicoOrigem",1L); c.setVariable("dataMinima",SemanaProjeto.INICIO);
  html=engine.process("producao",c);
  if(!html.contains("name=\"historicoOrigem\"")||!html.contains("foto-op")||!html.contains("semanaAtualizacao"))throw new AssertionError("Edição, foto, semana");
  c.removeVariable("historicoOrigem");
  var r=new HistoricoProducao();r.setOrdemProducao(ordem);r.setDataAtualizacao(LocalDate.of(2026,8,3));r.setStatusProcesso("Interrompido");r.setMotivoInterrupcao("ERRO NO SISTEMA");r.setEtapa("Envase");r.setOperador("teste");
  try { var campo=HistoricoProducao.class.getDeclaredField("id"); campo.setAccessible(true); campo.set(r,1L); }
  catch (ReflectiveOperationException e) {throw new AssertionError(e);}
  c.setVariable("registrosComEvidencia", Set.of(1L));
  c.setVariable("registrosComRevisoes", Set.of(1L));
  c.setVariable("registros",List.of(r)); c.setVariable("podeValidar",true);
  html=engine.process("historico",c);
  if(!html.contains("data-semana=\"1\"")||!html.contains("/historico/editar")||!html.contains("form=\"editar-1\"")||!html.contains("name=\"tokenEdicao\"")||!html.contains("name=\"observacao\"")||!html.contains("/historico/revisoes/1")||html.contains("/producao/editar")||!html.contains("/historico/foto/1"))throw new AssertionError("Histórico: semana e lápis");
  r.setMotivoInterrupcao(null);
  r.setStatusProcesso("Abandonado");
  html=engine.process("historico",c);
  if(!html.contains("Registro antigo")||!html.contains("Abandonado")) throw new AssertionError("Legado");
  c.setVariable("registros",List.of()); engine.process("historico",c);
  System.out.println("historico OK");
  var semana=new IndicadoresProjetoService.Semana(1,"03/08/2026","09/08/2026",1,2,3,4);
  c.setVariable("resumoProjeto",new IndicadoresProjetoService.Resumo(List.of(semana),1,2,3,4,Map.of(),Map.of(),
          new IndicadoresProjetoService.Integracao(10,1,2,3,1,true)));
  c.setVariable("semanasProjeto",List.of(semana));c.setVariable("graficosProjeto",List.of());
  c.setVariable("graficos",List.of());c.setVariable("implantacaoSemanal",List.of());c.setVariable("totalOps",0);
  c.setVariable("intervaloInvalido",false);c.setVariable("tipoLote","TODOS");
  c.setVariable("semanaSelecionada",1);
  c.setVariable("inicioEfetivo",SemanaProjeto.INICIO);
  c.setVariable("fimEfetivo",SemanaProjeto.INICIO.plusDays(6));
  html=engine.process("relatorios",c);
  if(!html.contains("exportarPdf")||!html.contains("semanaRelatorio")||
          !html.contains("OPs integradas ao Opcenter")||!html.contains("70,0%")||
          !html.contains("28,6%")||!html.contains("report-donut")||
          !html.contains("Sem atualização válida"))throw new AssertionError("Indicadores, PDF e semana");
  c.setVariable("resumoProjeto",new IndicadoresProjetoService.Resumo(List.of(),0,0,0,0,Map.of(),Map.of(),
          new IndicadoresProjetoService.Integracao(0,0,0,0,0,false)));
  c.setVariable("semanasProjeto",List.of());
  html=engine.process("relatorios",c);
  if(!html.contains("Não há pares OP/lote")||!html.contains("Nenhuma OP integrada"))throw new AssertionError("Painel vazio");
  System.out.println("relatorios OK");
  var conta=new Usuario("teste","Teste","hash",false);
  c.setVariable("contas",List.of(conta));c.setVariable("eventos",new org.springframework.data.domain.SliceImpl<>(List.of()));
  engine.process("usuarios",c);System.out.println("usuarios OK");
  c.setVariable("param",Map.of("error",false,"logout",false,"senhaAlterada",false,"sessaoEncerrada",false));
  engine.process("login",c);System.out.println("login OK");
 }
}
