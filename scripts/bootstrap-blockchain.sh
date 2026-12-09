
#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

BESU_COMPOSE="compose-besu.yaml"
MAVEN_IMAGE="maven:3.9-eclipse-temurin-26"
ENV_FILE="${ENV_FILE:-.env}"
ADDRESSES_FILE="blockchain-addresses.env"

# Carrega somente a senha do .env, sem interpretar o arquivo inteiro.
if [[ -z "${COMPANY_WALLET_PASSWORD:-}" && -f "$ROOT/.env" ]]; then
    COMPANY_WALLET_PASSWORD="$(
        sed -n 's/^COMPANY_WALLET_PASSWORD=//p' "$ROOT/.env" | head -n 1
    )"

    COMPANY_WALLET_PASSWORD="${COMPANY_WALLET_PASSWORD#\"}"
    COMPANY_WALLET_PASSWORD="${COMPANY_WALLET_PASSWORD%\"}"
    COMPANY_WALLET_PASSWORD="${COMPANY_WALLET_PASSWORD#\'}"
    COMPANY_WALLET_PASSWORD="${COMPANY_WALLET_PASSWORD%\'}"
fi

if [[ -z "${COMPANY_WALLET_PASSWORD:-}" ]]; then
    echo "ERRO: configure COMPANY_WALLET_PASSWORD no arquivo .env."
    exit 1
fi

export COMPANY_WALLET_PASSWORD

# Descobre o nome completo de uma classe Java.
find_main_class() {
    local source="$1"
    local package
    local class_name

    if [[ ! -f "$source" ]]; then
        echo "ERRO: classe não encontrada: $source" >&2
        exit 1
    fi

    package="$(sed -n \
        's/^[[:space:]]*package[[:space:]]\+\(.*\);/\1/p' \
        "$source" | head -n 1)"

    class_name="$(basename "$source" .java)"

    if [[ -n "$package" ]]; then
        echo "${package}.${class_name}"
    else
        echo "$class_name"
    fi
}

# Executa uma classe Java usando Maven dentro de um container.
run_java_main() {
    local main_class="$1"

    echo
    echo ">> Executando ${main_class}"

    docker run --rm \
        --add-host=host.docker.internal:host-gateway \
        -v "$ROOT":/app \
        -w /app \
        -e COMPANY_WALLET_PASSWORD \
        -e BESU_RPC_URL=http://host.docker.internal:8545 \
        "$MAVEN_IMAGE" \
        mvn -q -DskipTests compile \
        org.codehaus.mojo:exec-maven-plugin:3.5.0:java \
        "-Dexec.mainClass=${main_class}"
}

# Atualiza uma variável no .env sem duplicá-la.
update_env() {
    local key="$1"
    local value="$2"
    local temp="${ENV_FILE}.tmp"

    touch "$ENV_FILE"

    awk -F= -v key="$key" '$1 != key' "$ENV_FILE" > "$temp"
    printf '%s=%s\n' "$key" "$value" >> "$temp"

    mv "$temp" "$ENV_FILE"
}

echo "=========================================="
echo "      VAIJUNTO - BOOTSTRAP BLOCKCHAIN"
echo "=========================================="

# 1. Remove a rede e os containers anteriores.
echo
echo ">> Removendo containers e rede Besu anteriores..."

docker compose -f "$BESU_COMPOSE" down --remove-orphans

# Remove containers antigos com nomes fixos, caso tenham sobrado.
for container in besu-node1 besu-node2 besu-node3; do
    if docker container inspect "$container" >/dev/null 2>&1; then
        echo ">> Removendo container antigo: $container"
        docker rm -f "$container"
    fi
done

# 2. Recria genesis e chaves dos validadores.
echo
echo ">> Recriando a rede..."

SETUP_OUTPUT="$(bash scripts/setup-besu.sh)"

echo "$SETUP_OUTPUT"

BOOTNODE="$(
    printf '%s\n' "$SETUP_OUTPUT" |
    sed -n 's/^BESU_BOOTNODE=//p' |
    tail -n 1
)"

if [[ -z "$BOOTNODE" ]]; then
    echo "ERRO: não foi possível obter o endereço do bootnode."
    exit 1
fi

update_env "BESU_BOOTNODE" "$BOOTNODE"

echo ">> Bootnode registrado no .env."

# 3. Inicia os nós Besu.
echo
echo ">> Iniciando os nós Besu..."

if ! docker compose -f "$BESU_COMPOSE" up -d; then
    echo "ERRO: não foi possível iniciar os nós Besu."
    echo "Verifique conflitos de rede Docker ou containers existentes."
    exit 1
fi

# 4. Aguarda o RPC do node1.
echo
echo ">> Aguardando o RPC do Besu..."

RPC_READY=false

for attempt in $(seq 1 60); do
    if curl -s \
        --max-time 3 \
        -H "Content-Type: application/json" \
        --data '{"jsonrpc":"2.0","method":"eth_blockNumber","params":[],"id":1}' \
        http://localhost:8545 | grep -q '"result"'; then
        RPC_READY=true
        break
    fi

    sleep 2
done

if [[ "$RPC_READY" != true ]]; then
    echo "ERRO: node1 não respondeu ao RPC em http://localhost:8545"
    echo "Verifique os logs com:"
    echo "docker compose -f $BESU_COMPOSE logs node1"
    exit 1
fi

echo ">> RPC disponível."

# 5. Descobre as classes Java.
WALLET_GENERATOR_SOURCE="$(
    find src/main/java -name CompanyWalletGenerator.java -print -quit
)"

CONTRACT_DEPLOY_SOURCE="$(
    find src/main/java -name ContractDeploy.java -print -quit
)"

if [[ -z "$WALLET_GENERATOR_SOURCE" ]]; then
    echo "ERRO: CompanyWalletGenerator.java não encontrado."
    exit 1
fi

if [[ -z "$CONTRACT_DEPLOY_SOURCE" ]]; then
    echo "ERRO: ContractDeploy.java não encontrado."
    exit 1
fi

WALLET_GENERATOR="$(find_main_class "$WALLET_GENERATOR_SOURCE")"
CONTRACT_DEPLOY="$(find_main_class "$CONTRACT_DEPLOY_SOURCE")"

# 6. Gera as carteiras das empresas.
echo
echo ">> Gerando carteiras das empresas..."
run_java_main "$WALLET_GENERATOR"

# 7. Implanta os contratos.
echo
echo ">> Implantando e configurando os contratos..."

rm -f "$ADDRESSES_FILE"

run_java_main "$CONTRACT_DEPLOY"

# 9. Incorpora os endereços ao .env.
echo
echo ">> Atualizando $ENV_FILE..."

while IFS='=' read -r key value; do
    [[ -z "$key" ]] && continue
    [[ "$key" =~ ^[[:space:]]*# ]] && continue

    update_env "$key" "$value"
done < "$ADDRESSES_FILE"

echo
echo "=========================================="
echo "       BLOCKCHAIN CONFIGURADA"
echo "=========================================="
echo
echo "Genesis: recriado"
echo "Validadores: inicializados"
echo "Carteiras: geradas"
echo "Contratos: implantados"
echo "Reputation: configurada com Payment"
echo
echo "Endereços implantados:"
cat "$ADDRESSES_FILE"
echo
echo "Variáveis atualizadas em: $ENV_FILE"
echo
echo "Agora você pode iniciar os servidores."
