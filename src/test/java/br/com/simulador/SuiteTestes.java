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

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Suite de Testes Unitarios e de Integracao para o Simulador de Hidrometro.
 */
public class SuiteTestes {

    private static int total = 0;
    private static int passaram = 0;
    private static int falharam = 0;

    @FunctionalInterface
    interface CasoDeTeste {
        void executar() throws Exception;
    }

    private static void executarTeste(String id, String tipo, String nome, CasoDeTeste teste) {
        total++;
        try {
            teste.executar();
            passaram++;
            System.out.printf("[PASSOU] [%s] (%s) %s%n", id, tipo, nome);
        } catch (Throwable t) {
            falharam++;
            System.out.printf("[FALHOU] [%s] (%s) %s -> %s%n", id, tipo, nome, t.getMessage());
        }
    }

    private static void assertTrue(boolean condicao, String msg) {
        if (!condicao) throw new AssertionError(msg);
    }

    private static void assertEquals(Object esperado, Object atual, String msg) {
        if (esperado == null ? atual != null : !esperado.equals(atual)) {
            throw new AssertionError(msg + " (esperado=" + esperado + ", atual=" + atual + ")");
        }
    }

    private static void assertEqualsFloat(float esperado, float atual, float delta, String msg) {
        if (Math.abs(esperado - atual) > delta) {
            throw new AssertionError(msg + " (esperado=" + esperado + ", atual=" + atual + ")");
        }
    }

    public static void main(String[] args) {
        System.out.println("=================================================================");
        System.out.println("  EXECUCAO DA SUITE DE TESTES - SIMULADOR DE HIDROMETRO (SHA)");
        System.out.println("=================================================================");

        // --- TESTES UNITARIOS ---
        executarTeste("UT-01", "Unitario", "Bitola.fromString converte bitolas validas e rejeita invalida", () -> {
            assertEquals(Bitola.MEIA, Bitola.fromString("1/2"), "Bitola 1/2");
            assertEquals(Bitola.TRES_QUARTOS, Bitola.fromString("3/4"), "Bitola 3/4");
            assertEquals(Bitola.QUATRO, Bitola.fromString("4"), "Bitola 4");
            boolean lancou = false;
            try {
                Bitola.fromString("5");
            } catch (IllegalArgumentException e) {
                lancou = true;
            }
            assertTrue(lancou, "Deveria lancar IllegalArgumentException para bitola '5'");
        });

        executarTeste("UT-02", "Unitario", "ControleVazao normaliza percentual e aplica saturacao (0..100%)", () -> {
            ControleVazao cv = new ControleVazao();
            assertEquals(100, cv.getPercentual(), "Percentual padrao deve ser 100");
            cv.setMultiplicador(50);
            assertEquals(50, cv.getPercentual(), "Percentual ajustado para 50");
            assertTrue(Math.abs(cv.getMultiplicador() - 0.5) < 1e-6, "Multiplicador deve ser 0.5");
            cv.setMultiplicador(-15);
            assertEquals(0, cv.getPercentual(), "Percentual negativo deve saturar em 0");
            cv.setMultiplicador(180);
            assertEquals(100, cv.getPercentual(), "Percentual acima de 100 deve saturar em 100");
        });

        executarTeste("UT-03", "Unitario", "PerfilMadrugada valida faixa horaria e intervalo de velocidade", () -> {
            PerfilMadrugada perfil = new PerfilMadrugada(1.5f, 2.8f, 0, 5);
            assertTrue(perfil.isAtivo(0), "Hora 0 deve estar ativa");
            assertTrue(perfil.isAtivo(5), "Hora 5 deve estar ativa");
            assertTrue(!perfil.isAtivo(6), "Hora 6 nao deve estar ativa");
            Random rnd = new Random(42);
            for (int i = 0; i < 20; i++) {
                float v = perfil.getVelocidade(rnd);
                assertTrue(v >= 1.5f && v <= 2.8f, "Velocidade fora da faixa: " + v);
            }
        });

        executarTeste("UT-04", "Unitario", "ConfigLoader carrega config/config.txt e falha rapido em arquivo ausente", () -> {
            ConfigLoader loader = new ConfigLoader();
            SimulatorConfig cfg = loader.carregarDeArquivo("config/config.txt");
            assertEquals(Bitola.TRES_QUARTOS, cfg.getBitola(), "Bitola esperada 3/4");
            assertEquals(3600, cfg.getEscalaDeTempo(), "Escala de tempo esperada 3600");
            assertEqualsFloat(3.0f, cfg.getPressaoMinima(), 0.001f, "Pressao minima");
            assertEqualsFloat(6.0f, cfg.getPressaoMaxima(), 0.001f, "Pressao maxima");
            assertTrue(cfg.isSimularAr(), "simularAr deve ser true");

            boolean lancou = false;
            try {
                loader.carregarDeArquivo("config/nao_existe.txt");
            } catch (RuntimeException e) {
                lancou = true;
            }
            assertTrue(lancou, "Deveria lancar RuntimeException para arquivo inexistente");
        });

        executarTeste("UT-05", "Unitario", "Medidor inicia zerado e acumula volume (fluxo * intervalo)", () -> {
            SimulatorConfig cfg = new ConfigLoader().carregarDeArquivo("config/config.txt");
            ControleVazao cv = new ControleVazao();
            List<PerfilDeConsumoStrategy> estrategias = List.of(new PerfilMadrugada(1.5f, 1.5f, 0, 23));
            Entrada e0 = new Entrada(0, cfg, estrategias, cv);
            Medidor medidor = new Medidor(e0);
            assertEqualsFloat(0.0f, medidor.getM3(), 1e-6f, "Volume inicial deve ser 0");

            Entrada e1 = new Entrada(3600, cfg, estrategias, cv);
            medidor.atualizarMedicao(e1, 10);
            float esperado = e1.calcularFluxo() * 10;
            assertEqualsFloat(esperado, medidor.getM3(), 1e-6f, "Volume acumulado incorreto");
            assertTrue(medidor.getM3() > 0.0f, "Volume acumulado deve ser positivo");
        });

        executarTeste("UT-06", "Unitario", "ConfigLoader rejeita pressaoMinima maior que pressaoMaxima", () -> {
            Path temp = Files.createTempFile("config_invalido_", ".txt");
            try {
                Files.writeString(temp,
                        "bitola = 3/4\n" +
                        "pressaoMinima = 8.0\n" +
                        "pressaoMaxima = 2.0\n");
                ConfigLoader loader = new ConfigLoader();
                boolean lancou = false;
                try {
                    loader.carregarDeArquivo(temp.toString());
                } catch (IllegalArgumentException e) {
                    lancou = true;
                }
                assertTrue(lancou, "ConfigLoader aceitou pressaoMinima (8.0) > pressaoMaxima (2.0) sem lancar IllegalArgumentException");
            } finally {
                Files.deleteIfExists(temp);
            }
        });

        // --- TESTES DE INTEGRACAO ---
        executarTeste("IT-01", "Integracao", "ConfigLoader + HidrometroSimulator + Observador notificam e acumulam consumo", () -> {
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
            assertEquals(3600, temposNotificados.get(0), "Tempo 1o passo");
            assertEquals(10800, temposNotificados.get(2), "Tempo 3o passo");
            assertTrue(volumesNotificados.get(2) > volumesNotificados.get(0), "Volume deve crescer ao longo da simulacao");
        });

        executarTeste("IT-02", "Integracao", "HidrometroSimulator + ControleVazao (0%) + Entrada respeita simularAr=false", () -> {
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
            assertEqualsFloat(0.0f, volumeFinal[0], 1e-6f, "Com vazao 0% e simularAr=false, volume deve permanecer 0");
        });

        executarTeste("IT-03", "Integracao", "HidrometroFachada mantem instancia Singleton e trata instancia inexistente", () -> {
            HidrometroFachada f1 = HidrometroFachada.getInstancia();
            HidrometroFachada f2 = HidrometroFachada.getInstancia();
            assertTrue(f1 == f2, "HidrometroFachada deve retornar a mesma instancia Singleton");
            f1.configSimuladorSHA("config/config.txt");
            f1.modificaVazaoSHA("id_inexistente", 50);
            f1.finalizaSHA("id_inexistente");
        });

        System.out.println("=================================================================");
        System.out.printf("  RESUMO: Total=%d | Passaram=%d | Falharam=%d%n", total, passaram, falharam);
        System.out.println("=================================================================");
    }
}
