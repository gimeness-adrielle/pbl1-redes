# VaiJunto

Projeto acadêmico desenvolvido para o PBL da disciplina de Redes de Computadores, explorando assuntos
como sockets TCP/IP, APIs REST, arquitetura cliente-servidor, arquitetura peer-to-peer e blockchain.

O projeto simula uma plataforma de caronas na qual motoristas podem cadastrar viagens
com rotas entre cidades e passageiros podem pesquisar itinerários, realizando reservas 
de forma concorrente e atomicamente segura.

## Explicação do Projeto

### 1. Arquitetura e plataforma

A solução tem duas camadas. Os **servidores das empresas** (Spring Boot) atendem os clientes por sockets e conversam entre si por REST. 
A **rede blockchain** tem 3 nós, um por empresa. Cada servidor se integra ao ledger falando por JSON-RPC (Web3j) com o **nó da sua empresa**, 
e as regras de dinheiro e reputação ficam em três contratos Solidity: `VaiJuntoToken`, `Payment` e `Reputation`.

A rede é **permissionada** porque somente os nós autorizados pelas empresas participam do consenso. 
Dessa forma, as organizações compartilham os registros necessários sem abrir mão da independência de seus próprios servidores.
Uma rede pública traria custo, latência e exposição desnecessária dos dados do consórcio.

- **Plataforma:** foi utilizado uma plataforma de blockchain, o Hyperledger Besu, em vez de uma implementação própria, o esforço ficou concentrado nas regras de negócio.

### 2. Consenso e disponibilidade

O consenso é o **QBFT**. Ele permite que os nós validadores concordem sobre a ordem das transações e sobre os blocos que serão adicionados à 
blockchain, mesmo diante de determinadas falhas de comunicação ou comportamento de nós.

- **Falhas:** com 3 validadores, a rede continua com **1 nó parado**. Com 2 parados, ela para de produzir blocos (sem corromper nada) e retoma quando o quórum volta.
- **Retorno de um nó:** ao voltar, ele sincroniza com os pares os blocos que perdeu e volta a validar.
- **Limitação:** o QBFT tolera falha por parada de 1 nó, mas **nenhuma falha bizantina** (seriam necessários 4 validadores para tolerar 1 nó malicioso).

### 3. Imutabilidade e adulteração

Cada bloco contém o hash do anterior, então alterar um registro antigo muda o hash dele e invalida todos os seguintes. 
O cabeçalho também carrega as assinaturas de pelo menos 2 validadores, que um nó sozinho não consegue forjar. Todos os nós guardam a cópia completa e verificam cada bloco recebido. 
Nos contratos, não existe função de editar ou apagar registros, e eles não são atualizáveis.

### 4. Moeda digital e gasto duplo

O `VaiJuntoToken` é um **ERC-20** (OpenZeppelin) com 2 casas decimais (1 token = R$ 1,00 = 100 unidades).

- **Emissão:** somente os endereços das empresas, definidos na implantação, podem emitir créditos (usado no crédito inicial do cadastro).
- **Modelo de saldos:** modelo **de contas**: o estado do contrato é replicado em todos os nós. Cada transferência gera um evento `Transfer` permanente.
- **Gasto duplo:** é impedido porque as transações têm uma ordem total definida pelo consenso, o contrato confere o saldo no momento da execução (e reverte se faltar) e cada conta tem um nonce que impede repetir uma transação assinada.

### 5. Pagamento do itinerário

- **Comprometimento:** ao reservar, o contrato `Payment` retira o **total do itinerário** do passageiro numa única transação e registra, por trecho, o motorista, o valor, a partida e a chegada. A reserva fica **pendente**.
- **Divisão entre empresas:** cada trecho guarda o endereço do **seu** motorista, e o pagamento vai para esse endereço, qualquer que seja a empresa dele.
- **Liberação:** depois da chegada, o passageiro libera o pagamento (exige presença confirmada). Se não o fizer, qualquer um pode liberá-lo após o prazo de confirmação. Se um motorista cancelar, o itinerário inteiro é devolvido.
- **Consistência com o 2PC:** o saldo é travado **antes** do 2PC. Se o 2PC confirma, a reserva é confirmada na rede; se aborta, o saldo é devolvido integralmente. A recuperação do servidor repete essas chamadas de forma idempotente, lendo o estado da cadeia.

### 6. Regras de cancelamento

As regras estão no contrato `Payment`, com parâmetros imutáveis definidos na implantação (janela de cancelamento e percentual de retenção).

- **Passageiro:** para cada trecho que ainda não partiu, se faltar **menos** que a janela, recebe (100 − retenção)%, o motorista fica com a retenção e é registrado um cancelamento tardio; caso contrário, recebe 100%. Depois da partida, não há devolução.
- **Motorista:** se cancelar, o passageiro recebe 100% de todo o itinerário, e um cancelamento tardio é registrado no motorista quando for dentro da janela.
- **Decisão do prazo:** o contrato compara o horário do **bloco** (definido pelo proponente e validado pelos demais validadores) com a partida de cada trecho. O servidor da empresa apenas encaminha o pedido, e não decide nada.

### 7. Reputação

O contrato `Reputation` guarda registros **append-only** por endereço de carteira: avaliação (1 a 5), cancelamento tardio, viagem sem presença confirmada (a ausência no embarque) e denúncia (4 categorias e texto de até 280 caracteres). **Só o contrato `Payment` escreve**, e cada registro nasce de um fato que ele verificou: avaliar exige presença confirmada e pagamento liberado, denunciar exige ser participante do trecho depois da partida (uma vez por trecho). Não existe função de editar ou apagar, então nenhuma empresa pode ocultar um registro.

- **Mudança de empresa:** o histórico pertence ao **endereço**, e não à empresa, então acompanharia a identidade. Hoje, porém, cada cadastro cria uma carteira nova, e um usuário que se registra em outra empresa começa sem histórico. Resolver isso exigiria uma identidade única do consórcio ou a portabilidade da chave, o que não foi implementado.

### 8. Identidade e assinatura

Cada usuário recebe, no cadastro, um par de chaves (uma carteira), e o endereço é a sua identidade. A chave privada fica em um **keystore criptografado** (scrypt, com senha vinda do ambiente) no servidor da **empresa do próprio usuário** e nunca vai ao cliente nem a outras empresas. Toda operação de valor ou reputação é uma transação assinada, e os contratos usam `msg.sender`:

- só o dono gasta o próprio saldo;
- a reserva é sempre de quem a criou;
- só o passageiro com pagamento liberado pode avaliar;
- só o motorista do trecho pode cancelá-lo;
- cada registro de reputação guarda o autor.

### 9. Auditoria

O menu principal do cliente tem uma opção de auditoria que não exige login e **conecta direto a um nó Besu**, sem passar pelo servidor de nenhuma empresa. Ela lê o estado dos contratos e os eventos registrados na cadeia:

- **Itinerário (reserva):** situação atual, trechos e linha do tempo (criada, confirmada, presença, pago, reembolsado);
- **Saldo:** valor atual;
- **Usuário:** reputação.

Os usuários são identificados pelo endereço da carteira, e os dados que ficam só nos servidores (nomes, rotas) não aparecem.

### 10. Testes

#### VaiJuntoTokenBlockchainTest

Testa:

- Autorização de empresas para emissão de tokens;

- Emissão de créditos para usuários;

- Transferências entre carteiras;

- Rejeição de emissão por usuários não autorizados;

- Rejeição de transferências sem saldo suficiente;

- Replicação e consulta do estado do token em outro nó Besu.

#### PaymentBlockchainTest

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


### 11. Emulação

Os nós Besu, os servidores das empresas e os clientes rodam em contêineres Docker. No laboratório, cada computador executa um nó e o servidor da sua empresa, e os servidores se comunicam por REST e cada um usa o nó da própria máquina.

- **Interrupção de um nó:** parar o contêiner do nó (`docker stop`); a rede continua com os outros dois.
- **Adulteração de um nó:** o script de adulteração corrompe a base do nó, ou o faz operar com um genesis diferente, e o reinicia.

## Comparação arquitetural: Problema 2 x Problema 3

A principal mudança do Problema 2 para o Problema 3 foi a introdução de uma camada de confiança compartilhada. 
No Problema 2, a distribuição estava concentrada na cooperação entre servidores independentes para coordenar as reservas. 
No Problema 3, além dessa distribuição operacional, informações financeiras e de reputação passaram a ser registradas em 
uma infraestrutura blockchain, cuja validação não depende da confiança em uma empresa específica.

Assim, a arquitetura do Problema 3 não elimina os servidores das empresas nem a necessidade de coordenação das reservas. 
Ela acrescenta uma rede blockchain e contratos inteligentes para descentralizar o controle sobre saldos, pagamentos e reputação.

| Aspecto | Problema 2 — Consórcio de Caronas                                                                                                     | Problema 3 — VaiJunto com Blockchain                                                                                                                             |
|---|---------------------------------------------------------------------------------------------------------------------------------------|------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| **Arquitetura geral** | Sistema distribuído composto por servidores independentes, um para cada empresa.                                                      | Mantém os servidores independentes e acrescenta uma rede blockchain compartilhada entre as empresas.                                                             |
| **Nós da rede** | Cada empresa possui seu próprio servidor, responsável por seus dados e operações.                                                     | Cada empresa mantém seu servidor de aplicação e executa um nó blockchain participante da rede.                                                                   |
| **Comunicação entre empresas** | Comunicação por APIs REST disponibilizadas pelos servidores.                                                                          | Continua utilizando APIs REST. A blockchain acrescenta comunicação P2P entre os nós e interação com os contratos inteligentes.                                   |
| **Coordenação distribuída** | Implementada pela aplicação, utilizando mecanismos de coordenação distribuída para garantir operações consistentes.                   | A aplicação continua responsável pela coordenação dos fluxos de negócio. O consenso blockchain valida e ordena as transações registradas no livro-razão.         |
| **Armazenamento de dados** | Cada servidor mantém os dados de sua própria empresa, sem banco de dados central compartilhado.                                       | Os dados operacionais continuam sob responsabilidade das empresas. Registros financeiros e de reputação passam a ser compartilhados e persistidos na blockchain. |
| **Autoridade sobre os dados** | Cada empresa administra os dados armazenados em seu próprio servidor.                                                                 | Nenhuma empresa pode alterar ou apagar unilateralmente os registros confirmados na blockchain.                                                                   |
| **Tolerância a falhas** | O sistema deve detectar indisponibilidade de servidores e recuperar operações sem deixar reservas incompletas ou recursos bloqueados. | A rede blockchain deve continuar operando com a indisponibilidade de participantes, desde que os requisitos do mecanismo de consenso sejam atendidos.            |
| **Regras de negócio** | As regras são executadas principalmente pelas aplicações dos servidores das empresas.                                                 | Parte das regras financeiras e de reputação é implementada em contratos inteligentes, executados de forma compartilhada pelos nós.                               |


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
