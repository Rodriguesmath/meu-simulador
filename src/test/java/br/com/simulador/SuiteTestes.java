package test.java.br.com.simulador;

import main.java.br.com.simulador.config.Bitola;
import main.java.br.com.simulador.config.ConfigLoader;
import main.java.br.com.simulador.config.SimulatorConfig;
import main.java.br.com.simulador.fachada.HidrometroFachada;
import main.java.br.com.simulador.hidrometro.ControleVazao;
import main.java.br.com.simulador.hidrometro.Entrada;
import main.java.br.com.simulador.hidrometro.HidrometroSimulator;
import main.java.br.com.simulador.hidrometro.Medidor;
import main.java.br.com.simulador.observer.Observador;
import main.java.br.com.simulador.strategy.PerfilDeConsumoStrategy;
import main.java.br.com.simulador.strategy.PerfilMadrugada;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.platform.engine.TestExecutionResult;
import org.junit.platform.engine.discovery.DiscoverySelectors;
import org.junit.platform.launcher.Launcher;
import org.junit.platform.launcher.LauncherDiscoveryRequest;
import org.junit.platform.launcher.TestExecutionListener;
import org.junit.platform.launcher.TestIdentifier;
import org.junit.platform.launcher.core.LauncherDiscoveryRequestBuilder;
import org.junit.platform.launcher.core.LauncherFactory;
import org.junit.platform.launcher.listeners.SummaryGeneratingListener;
import org.junit.platform.launcher.listeners.TestExecutionSummary;

import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Suite de Testes Unitarios e de Integracao (JUnit 5) para o Simulador de Hidrometro.
 */
public class SuiteTestes {

    // --- TESTES UNITARIOS ---

    @Test
    @DisplayName("[UT-01] (Unitario) Bitola.fromString converte bitolas validas e rejeita invalida")
    void deveConverterBitolasValidasERejeitarInvalida() {
        assertEquals(Bitola.MEIA, Bitola.fromString("1/2"), "Bitola 1/2");
        assertEquals(Bitola.TRES_QUARTOS, Bitola.fromString("3/4"), "Bitola 3/4");
        assertEquals(Bitola.QUATRO, Bitola.fromString("4"), "Bitola 4");
        assertThrows(IllegalArgumentException.class, () -> Bitola.fromString("5"),
                "Deveria lancar IllegalArgumentException para bitola '5'");
    }

    @Test
    @DisplayName("[UT-02] (Unitario) ControleVazao normaliza percentual e aplica saturacao (0..100%)")
    void deveNormalizarPercentualEAplicarSaturacao() {
        ControleVazao cv = new ControleVazao();
        assertEquals(100, cv.getPercentual(), "Percentual padrao deve ser 100");
        cv.setMultiplicador(50);
        assertEquals(50, cv.getPercentual(), "Percentual ajustado para 50");
        assertEquals(0.5, cv.getMultiplicador(), 1e-6, "Multiplicador deve ser 0.5");
        cv.setMultiplicador(-15);
        assertEquals(0, cv.getPercentual(), "Percentual negativo deve saturar em 0");
        cv.setMultiplicador(180);
        assertEquals(100, cv.getPercentual(), "Percentual acima de 100 deve saturar em 100");
    }

    @Test
    @DisplayName("[UT-03] (Unitario) PerfilMadrugada valida faixa horaria e intervalo de velocidade")
    void deveValidarFaixaHorariaEIntervaloVelocidade() {
        PerfilMadrugada perfil = new PerfilMadrugada(1.5f, 2.8f, 0, 5);
        assertTrue(perfil.isAtivo(0), "Hora 0 deve estar ativa");
        assertTrue(perfil.isAtivo(5), "Hora 5 deve estar ativa");
        assertFalse(perfil.isAtivo(6), "Hora 6 nao deve estar ativa");
        Random rnd = new Random(42);
        for (int i = 0; i < 20; i++) {
            float v = perfil.getVelocidade(rnd);
            assertTrue(v >= 1.5f && v <= 2.8f, "Velocidade fora da faixa: " + v);
        }
    }

    @Test
    @DisplayName("[UT-04] (Unitario) ConfigLoader carrega config/config.txt e falha rapido em arquivo ausente")
    void deveCarregarConfiguracaoEFalharEmArquivoAusente() {
        ConfigLoader loader = new ConfigLoader();
        SimulatorConfig cfg = loader.carregarDeArquivo("config/config.txt");
        assertEquals(Bitola.TRES_QUARTOS, cfg.getBitola(), "Bitola esperada 3/4");
        assertEquals(600, cfg.getEscalaDeTempo(), "Escala de tempo esperada 600");
        assertEquals(3.0f, cfg.getPressaoMinima(), 0.001f, "Pressao minima");
        assertEquals(6.0f, cfg.getPressaoMaxima(), 0.001f, "Pressao maxima");
        assertTrue(cfg.isSimularAr(), "simularAr deve ser true");

        assertThrows(RuntimeException.class, () -> loader.carregarDeArquivo("config/nao_existe.txt"),
                "Deveria lancar RuntimeException para arquivo inexistente");
    }

    @Test
    @DisplayName("[UT-05] (Unitario) Medidor inicia zerado e acumula volume (fluxo * intervalo)")
    void deveIniciarZeradoEAcumularVolume() {
        SimulatorConfig cfg = new ConfigLoader().carregarDeArquivo("config/config.txt");
        ControleVazao cv = new ControleVazao();
        List<PerfilDeConsumoStrategy> estrategias = List.of(new PerfilMadrugada(1.5f, 1.5f, 0, 23));
        Entrada e0 = new Entrada(0, cfg, estrategias, cv);
        Medidor medidor = new Medidor(e0);
        assertEquals(0.0f, medidor.getM3(), 1e-6f, "Volume inicial deve ser 0");

        Entrada e1 = new Entrada(3600, cfg, estrategias, cv);
        medidor.atualizarMedicao(e1, 10);
        float esperado = e1.calcularFluxo() * 10;
        assertEquals(esperado, medidor.getM3(), 1e-6f, "Volume acumulado incorreto");
        assertTrue(medidor.getM3() > 0.0f, "Volume acumulado deve ser positivo");
    }

    @Test
    @DisplayName("[UT-06] (Unitario) ConfigLoader rejeita pressaoMinima maior que pressaoMaxima")
    void deveRejeitarPressaoMinimaMaiorQueMaxima() throws Exception {
        Path temp = Files.createTempFile("config_invalido_", ".txt");
        try {
            Files.writeString(temp,
                    "bitola = 3/4\n" +
                    "pressaoMinima = 8.0\n" +
                    "pressaoMaxima = 2.0\n");
            ConfigLoader loader = new ConfigLoader();
            assertThrows(IllegalArgumentException.class, () -> loader.carregarDeArquivo(temp.toString()),
                    "ConfigLoader aceitou pressaoMinima (8.0) > pressaoMaxima (2.0) sem lancar IllegalArgumentException");
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    // --- TESTES DE INTEGRACAO ---

    @Test
    @DisplayName("[IT-01] (Integracao) ConfigLoader + HidrometroSimulator + Observador notificam e acumulam consumo")
    void deveNotificarObservadorEAcumularConsumo() {
        SimulatorConfig cfg = new ConfigLoader().carregarDeArquivo("config/config.txt");
        ControleVazao cv = new ControleVazao();
        HidrometroSimulator sim = new HidrometroSimulator(cfg, cv);

        List<Integer> temposNotificados = new ArrayList<>();
        List<Float> volumesNotificados = new ArrayList<>();
        sim.adicionarObservador(new Observador() {
            @Override
            public void atualizar(Medidor medidor, int tempoSimulado) {
                temposNotificados.add(tempoSimulado);
                volumesNotificados.add(medidor.getM3());
            }

            @Override
            public void simulacaoFinalizada(Medidor estadoFinal) {
            }
        });

        sim.avancarSimulacao();
        sim.avancarSimulacao();
        sim.avancarSimulacao();

        assertEquals(3, temposNotificados.size(), "Devem ocorrer 3 notificacoes");
        assertEquals(600, temposNotificados.get(0), "Tempo 1o passo");
        assertEquals(1800, temposNotificados.get(2), "Tempo 3o passo");
        assertTrue(volumesNotificados.get(2) > volumesNotificados.get(0), "Volume deve crescer ao longo da simulacao");
    }

    @Test
    @DisplayName("[IT-02] (Integracao) HidrometroSimulator + ControleVazao (0%) + Entrada respeita simularAr=false")
    void deveRespeitarVazaoZeroESimularArFalse() {
        SimulatorConfig cfg = new ConfigLoader().carregarDeArquivo("config/config.txt");
        cfg.setSimularAr(false);
        ControleVazao cv = new ControleVazao();
        cv.setMultiplicador(0);

        HidrometroSimulator sim = new HidrometroSimulator(cfg, cv);
        final float[] volumeFinal = {-1f};
        sim.adicionarObservador(new Observador() {
            @Override
            public void atualizar(Medidor medidor, int tempoSimulado) {
                volumeFinal[0] = medidor.getM3();
            }

            @Override
            public void simulacaoFinalizada(Medidor estadoFinal) {
            }
        });

        sim.avancarSimulacao();
        assertEquals(0.0f, volumeFinal[0], 1e-6f, "Com vazao 0% e simularAr=false, volume deve permanecer 0");
    }

    @Test
    @DisplayName("[IT-03] (Integracao) HidrometroFachada mantem instancia Singleton e trata instancia inexistente")
    void deveManterSingletonETratarInstanciaInexistente() {
        HidrometroFachada f1 = HidrometroFachada.getInstancia();
        HidrometroFachada f2 = HidrometroFachada.getInstancia();
        assertSame(f1, f2, "HidrometroFachada deve retornar a mesma instancia Singleton");
        f1.configSimuladorSHA("config/config.txt");
        f1.modificaVazaoSHA("id_inexistente", 50);
        f1.finalizaSHA("id_inexistente");
    }

    public static void main(String[] args) {
        LauncherDiscoveryRequest request = LauncherDiscoveryRequestBuilder.request()
                .selectors(DiscoverySelectors.selectClass(SuiteTestes.class))
                .build();

        SummaryGeneratingListener summaryListener = new SummaryGeneratingListener();
        Launcher launcher = LauncherFactory.create();
        launcher.registerTestExecutionListeners(summaryListener, new TestExecutionListener() {
            @Override
            public void executionFinished(TestIdentifier id, TestExecutionResult result) {
                if (id.isTest()) {
                    String status = result.getStatus() == TestExecutionResult.Status.SUCCESSFUL ? "PASSOU" : "FALHOU";
                    String erro = result.getThrowable().map(t -> " -> " + t.getMessage()).orElse("");
                    System.out.printf("[%s] %s%s%n", status, id.getDisplayName(), erro);
                }
            }
        });

        System.out.println("=================================================================");
        System.out.println("  EXECUCAO DA SUITE DE TESTES (JUNIT 5) - SIMULADOR (SHA)");
        System.out.println("=================================================================");
        launcher.execute(request);

        TestExecutionSummary summary = summaryListener.getSummary();
        summary.printTo(new PrintWriter(System.out, true));
        if (summary.getTotalFailureCount() > 0) {
            System.exit(1);
        }
    }
}
