JAVA := java
CP := src
JUNIT_JAR := lib/junit-platform-console-standalone-1.11.4.jar
JUNIT_URL := https://repo1.maven.org/maven2/org/junit/platform/junit-platform-console-standalone/1.11.4/junit-platform-console-standalone-1.11.4.jar

.PHONY: help run cli test

help:
	@echo "Comandos disponiveis:"
	@echo "  make run   - Inicia o simulador com interface grafica (Main)"
	@echo "  make cli   - Inicia o gerenciador via linha de comando (ClienteCLI)"
	@echo "  make test  - Executa a suite de testes unitarios e de integracao"

run:
	$(JAVA) -cp $(CP) src/main/java/br/com/simulador/Main.java

cli:
	$(JAVA) -cp $(CP) src/main/java/br/com/simulador/ClienteCLI.java

test:
	@if [ ! -f "$(JUNIT_JAR)" ]; then mkdir -p lib && curl -fsSL -o "$(JUNIT_JAR)" "$(JUNIT_URL)"; fi
	$(JAVA) -cp "$(CP):$(JUNIT_JAR)" src/test/java/br/com/simulador/SuiteTestes.java
