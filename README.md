# GoTogether

Projeto acadêmico desenvolvido para o PBL da disciplina de Redes de Computadores, explorando assuntos
como sockets TCP/IP, APIs REST, arquitetura cliente-servidor e arquitetura peer-to-peer.

O projeto simula uma plataforma de caronas na qual motoristas podem cadastrar viagens
com rotas entre cidades e passageiros podem pesquisar itinerários, realizando reservas 
de forma concorrente e atomicamente segura.

> AVISO: As chaves em `besu/node*/data/key` e o `genesis.json` são de **demonstração** e estão versionados de 
> propósito para que a rede suba com um único comando, sem excesso configuração prévia. **Não proteja nada de valor com elas.**

## Como rodar a aplicação

### Pré-requisitos
- Docker e Docker Compose

### Configurar rede blockchain (Hyperledger Besu, consenso QBFT)

A rede tem 3 nós validadores, um por empresa. As chaves dos nós **não estão
versionadas**: são geradas localmente a partir do modelo `besu/qbftConfigFile.json`.

1. Gere as chaves e o `genesis.json`

```bash
./scripts/setup-besu.sh
```
O script cria o `besu/genesis.json`, uma chave por nó em `besu/nodeN/data/key`
e imprime a linha `BESU_BOOTNODE=...`. Copie essa linha para o seu `.env`
(use `.env.example` como modelo). 

2. Suba os nós

```bash
docker compose -f compose-besu.yaml up -d
```

### 3. Verificar
```bash
curl -s -X POST http://localhost:8545 -H 'Content-Type: application/json' \
  --data '{"jsonrpc":"2.0","method":"net_peerCount","params":[],"id":1}'
```
Deve responder `0x2` (cada nó vê os outros dois). Use `eth_blockNumber`
para conferir que blocos estão sendo produzidos.

### Configurar o .env da aplicação:

O arquivo .env.example exemplifica a configuração do ambiente da aplicação. 
Está pré-definida as portas de cada servidor, basta informar o IP de cada um.

Em um terminal (executar o servidor):

```
docker compose up --build
```

Em outro terminal (executar o cliente):

```
docker compose -f compose-client.yaml up --build
```

### Executar em máquinas diferentes:

Escolha o servidor e o cliente que quer executar com o comando:

Para servidor (substitua server1 para o serviço que quer executar):

```
docker compose up --build server1
```

Para cliente (substitua client1 para o serviço que quer executar)

```
docker compose -f compose-client.yaml up --build client1
```

### Como rodar os testes

Primeiro, suba os servidores de teste:

```
docker compose -f compose-test.yaml up --build -d
```

Depois, rode os testes um por um:

```
docker compose -f compose-test.yaml run --rm test-runner mvn test -Dtest=TransactionE2ETest#shouldSuccessfullyBook_whenReservationIsValid -Dsurefire.useFile=false
```

```
docker compose -f compose-test.yaml run --rm test-runner mvn test -Dtest=TransactionE2ETest#shouldRejectReservation_whenNoSeatsAvailable -Dsurefire.useFile=false
```

```
docker compose -f compose-test.yaml run --rm test-runner mvn test -Dtest=TransactionE2ETest#shouldBookCorrectlyUnderDistributedLoad -Dsurefire.useFile=false
```

```
docker compose -f compose-test.yaml run --rm test-runner mvn test -Dtest=TransactionE2ETest#shouldRejectReservation_whenParticipantIsUnavailable -Dsurefire.useFile=false
```

```
docker compose -f compose-test.yaml run --rm test-runner mvn test -Dtest=TransactionE2ETest#shouldRespectPrecedence_whenServersCompeteForLastSeat -Dsurefire.useFile=false
```

### Alterando os contratos da blockchain

Caso seja necessário alterar os contratos da blockchain, é necessário instalar o Open Zeppelin.

#### 1.  Instalar OpenZeppelin

A aplicação utiliza a biblioteca OpenZeppelin como base para criar criptomoedas fungíveis (ERC-20). Instale a partir do comando:

```
git clone --depth 1 --branch v5.0.2 https://github.com/OpenZeppelin/openzeppelin-contracts.git blockchain/lib/openzeppelin
```

## Protocolo de comunicação

### (Sockets TCP/IP)

As mensagens são transmitidas em JSON.

Cada requisição possui a seguinte estrutura:

```
{ 
    "type": "TIPO_DA_OPERACAO", 
    "data": {} 
}    
```

As respostas possuem:

```
{ 
    "status": "OK", 
    "message": "Mensagem",
    "data": {} 
}    
```

## Operações do protocolo

| Tipo               | Usuário    | Descrição                        | Principais dados                    |
|--------------------|------------|----------------------------------|-------------------------------------|
| `LOGIN`              | Ambos      | Realiza autenticação do usuário  | E-mail e senha                      |
| `REGISTER`           | Ambos      | Registra uma nova conta          | Dados do usuário e tipo             |
| `PUBLISH_RIDE`       | Motorista  | Cadastra uma nova carona         | Rota, data, horário, vagas e preços |
| `LIST_RIDES`         | Motorista  | Lista as caronas do motorista    | —                                   |
| `DELETE_RIDE`        | Motorista  | Cancela uma carona própria       | ID da carona                        |
| `SEARCH_RIDES`       | Passageiro | Pesquisa itinerários disponíveis | Origem, destino e data              |
| `RESERVE_ITINERARY`  | Passageiro | Reserva um itinerário            | Trechos do itinerário               |
| `LIST_RESERVATIONS`  | Passageiro | Lista as reservas do passageiro  | —                                   |
| `DELETE_RESERVATION` | Passageiro | Cancela uma reserva              | ID da reserva                       |

## Exemplo de comunicação

Exemplo de requisição de login:

```
{
    "type": "LOGIN",
    "data": {
        "email": "usuario@email.com",
        "password": "123456"
    }
}
```

Exemplo de resposta:

```
{
    "status": "SUCCESS",
    "message": "Login realizado com sucesso.",
    "data": {}
}
```

### Descrição API REST

Consulte a descrição da API:

```
https://editor.swagger.io/?url=https://raw.githubusercontent.com/gimeness-adrielle/pbl1-redes/refs/heads/main/api-docs.json
```
