# GoTogether

Projeto acadêmico desenvolvido para o PBL da disciplina de Redes de Computadores, explorando assuntos
como sockets TCP/IP, APIs REST, arquitetura cliente-servidor, arquitetura peer-to-peer e blockchain.

O projeto simula uma plataforma de caronas na qual motoristas podem cadastrar viagens
com rotas entre cidades e passageiros podem pesquisar itinerários, realizando reservas 
de forma concorrente e atomicamente segura.

## Como rodar a aplicação

### Pré-requisitos
- Docker e Docker Compose

### Configurar rede blockchain (Hyperledger Besu, consenso QBFT)

A rede tem 3 nós validadores, um por empresa. As chaves dos nós **não estão
versionadas**: são geradas localmente a partir do modelo `besu/qbftConfigFile.json`.

1. Crie uma rede do zero com o script:

```bash
./scripts/bootstrap-blockchain.sh
```
O script cria o `besu/genesis.json`, uma chave por nó em `besu/nodeN/data/key`
e adiciona o BESU_BOOTNODE necessário no `.env` para subir a rede.
(use `.env.example` como modelo). 

Depois, sobe os nós, gera as carteiras das empresas e implanta os contratos inteligentes na blockchain.

2. Suba os nós separadamente com o comando:

```bash
docker compose -f compose-besu.yaml up -d
```

### Configurar o .env da aplicação:

O arquivo `.env.example` exemplifica a configuração do ambiente da aplicação. 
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
---

## Testes da Blockchain

1. Para testar, primeiro suba os nós validadores:

```
docker compose -f compose-besu.yaml up -d
```

2. Depois execute os testes com o script:

```
./scripts/test-blockchain.sh
```

### VaiJuntoTokenBlockchainTest

Testa:

- Autorização de empresas para emissão de tokens;

- Emissão de créditos para usuários;

- Transferências entre carteiras;

- Rejeição de emissão por usuários não autorizados;

- Rejeição de transferências sem saldo suficiente;

- Replicação e consulta do estado do token em outro nó Besu.

### PaymentBlockchainTest

Testa:

- Bloqueio e restituição de créditos;

- Cancelamento antecipado com restituição integral;

- Cancelamento tardio com retenção e distribuição proporcional entre motoristas;

- Confirmação de presença e liberação de pagamentos após o prazo;

- Registro de ausência e impacto na reputação;

- Cancelamento pelo motorista e registro da ocorrência;

- Proteção contra operações não autorizadas sobre reservas;

- Rejeição de reservas sem saldo suficiente;

- Denúncias entre passageiros e motoristas, com autoria e descrição registradas na blockchain;

- Prevenção de denúncias duplicadas e operações inválidas.

## Rodando em Máquinas Diferentes

Ajuste as portas e endereços IP no `.env` para cada servidor e cliente.

Suba os nós validadores da blockchain com o comando:

```
./scripts/start-besu-node.sh 1  -> No lugar de 1, use 2 ou 3 para os outros nós.
```

## Deploy dos Contratos

Reimplante os contratos na blockchain com o comando:

Exporte a senha do `.env`:

```bash
export $(grep '^COMPANY_WALLET_PASSWORD=' .env | xargs)
```

Depois, implante os contratos com o comando:

``` bash
docker run --rm \
--add-host=host.docker.internal:host-gateway \
-v "$(pwd -W):/app" \
-w /app \
-e COMPANY_WALLET_PASSWORD \
-e BESU_RPC_URL=http://host.docker.internal:8545 \
maven:3.9-eclipse-temurin-26 \
mvn -q -DskipTests compile \
org.codehaus.mojo:exec-maven-plugin:3.5.0:java \
-Dexec.mainClass=me.gimenez.server.blockchain.utils.ContractDeploy
```

## Alterando os contratos

> Os wrappers Java (`src/main/java/server/blockchain/contracts`) já estão versionados. Quem só executa o sistema não precisa fazer nada disso.

Se você alterar um contrato em `src/main/solidity/`, regenere os wrappers
(requer Docker):

```bash
./scripts/generate-wrappers.sh              # todos os contratos
./scripts/generate-wrappers.sh Payment      # apenas um
```

O script baixa o OpenZeppelin, compila os contratos, gera os wrappers e remove a
biblioteca ao final. Depois, reimplante os contratos e atualize os endereços no `.env`.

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
