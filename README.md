# Partilha Distribuída de Energia

Spring Boot 4.1 (Java 25), Angular 22, Apache Kafka, MongoDB 8 e Docker Compose.

## 1. Preparar o Ubuntu 22.04 (uma vez)

Só precisa de Docker (o Java, o Maven e o Node correm dentro dos contentores).

```bash
sudo apt update && sudo apt install -y ca-certificates curl jq
sudo install -m 0755 -d /etc/apt/keyrings
sudo curl -fsSL https://download.docker.com/linux/ubuntu/gpg -o /etc/apt/keyrings/docker.asc
sudo chmod a+r /etc/apt/keyrings/docker.asc
echo "deb [arch=$(dpkg --print-architecture) signed-by=/etc/apt/keyrings/docker.asc] https://download.docker.com/linux/ubuntu jammy stable" | sudo tee /etc/apt/sources.list.d/docker.list
sudo apt update
sudo apt install -y docker-ce docker-ce-cli containerd.io docker-buildx-plugin docker-compose-plugin
sudo usermod -aG docker $USER    # depois termine a sessão e volte a entrar
```

Recomendado: 8 GB de RAM e cerca de 6 GB livres em disco.

## 2. Arrancar

```bash
docker compose up -d --build     # a primeira vez demora vários minutos
docker compose ps
```

Abrir http://localhost:4200. Os testes JUnit correm durante a construção das imagens.

## 3. Demonstrar e testar

```bash
./scripts/demo.sh            # as 10 demonstrações (PAUSA=1 ./scripts/demo.sh para parar em cada uma)
./scripts/load-test.sh       # carga e concorrência
./scripts/add-node.sh node-loja "Loja"     # escalar com mais um nó
docker compose stop node-casa              # simular falha
docker compose start node-casa             # recuperar
```

## 4. Úteis

```bash
docker compose logs -f coordinator
docker compose exec kafka /opt/kafka/bin/kafka-topics.sh --bootstrap-server localhost:9092 --list
docker compose exec kafka /opt/kafka/bin/kafka-console-consumer.sh --bootstrap-server localhost:9092 --topic energy.inbox.node-casa
docker compose down          # parar (mantém os dados)
docker compose down -v       # parar e apagar os dados
```

## Estrutura

| Pasta | Conteúdo |
|---|---|
| `common` | DTOs, contrato dos eventos, publicação e deduplicação |
| `coordinator` | registo de participantes, detecção de falhas, algoritmo de alocação |
| `central` | produção e reserva central |
| `consumer-node` | dispositivos (um processo por nó) |
| `frontend` | Angular + Nginx |
| `docs` | arquitectura, diagramas, contratos, guia de defesa |
