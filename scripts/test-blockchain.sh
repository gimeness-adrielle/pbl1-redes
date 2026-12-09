
#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

MAVEN_IMAGE="maven:3.9-eclipse-temurin-26"
BESU_RPC_URL="${BESU_RPC_URL:-http://host.docker.internal:8545}"

echo "======================================"
echo "       TESTES DA BLOCKCHAIN"
echo "======================================"

# Verifica se o arquivo de configuração existe.
if [[ ! -f ".env" ]]; then
    echo "ERRO: arquivo .env não encontrado."
    exit 1
fi

# Carrega somente as variáveis necessárias, sem executar o .env como Bash.
read_env() {
    local key="$1"
    local value

    value="$(sed -n "s/^${key}=//p" .env | head -n 1)"

    value="${value#\"}"
    value="${value%\"}"
    value="${value#\'}"
    value="${value%\'}"

    printf '%s' "$value"
}

COMPANY_WALLET_PASSWORD="$(read_env COMPANY_WALLET_PASSWORD)"
TOKEN_CONTRACT_ADDRESS="$(read_env TOKEN_CONTRACT_ADDRESS)"
PAYMENT_CONTRACT_ADDRESS="$(read_env PAYMENT_CONTRACT_ADDRESS)"
REPUTATION_CONTRACT_ADDRESS="$(read_env REPUTATION_CONTRACT_ADDRESS)"

if [[ -z "$COMPANY_WALLET_PASSWORD" ]]; then
    echo "ERRO: COMPANY_WALLET_PASSWORD não configurada."
    exit 1
fi

if [[ -z "$TOKEN_CONTRACT_ADDRESS" ||
      -z "$PAYMENT_CONTRACT_ADDRESS" ||
      -z "$REPUTATION_CONTRACT_ADDRESS" ]]; then
    echo "ERRO: endereços dos contratos não encontrados no .env."
    echo "Execute o deploy dos contratos primeiro."
    exit 1
fi

echo "Imagem: $MAVEN_IMAGE"
echo "RPC: $BESU_RPC_URL"
echo
echo "Executando testes..."
echo

docker run --rm \
    --add-host=host.docker.internal:host-gateway \
    -v "$ROOT":/app \
    -v "${HOME}/.m2:/root/.m2" \
    -w /app \
    -e COMPANY_WALLET_PASSWORD="$COMPANY_WALLET_PASSWORD" \
    -e BESU_RPC_URL="$BESU_RPC_URL" \
    -e TOKEN_CONTRACT_ADDRESS="$TOKEN_CONTRACT_ADDRESS" \
    -e PAYMENT_CONTRACT_ADDRESS="$PAYMENT_CONTRACT_ADDRESS" \
    -e REPUTATION_CONTRACT_ADDRESS="$REPUTATION_CONTRACT_ADDRESS" \
    "$MAVEN_IMAGE" \
    mvn test \
    -Dtest=PaymentBlockchainTest,VaiJuntoTokenBlockchainTest

echo
echo "======================================"
echo "       TESTES CONCLUÍDOS"
echo "======================================"
