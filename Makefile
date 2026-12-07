JAVA := java
CP := src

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
	$(JAVA) -cp $(CP) src/test/java/br/com/simulador/SuiteTestes.java
