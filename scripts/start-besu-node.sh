
#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

NODE_ID="${1:-}"

if [[ "$NODE_ID" != "1" && "$NODE_ID" != "2" && "$NODE_ID" != "3" ]]; then
    echo "Uso: $0 <1|2|3>"
    exit 1
fi

ENV_FILE="$ROOT/.env"

if [[ ! -f "$ENV_FILE" ]]; then
    echo "ERRO: arquivo .env não encontrado."
    exit 1
fi

# Carrega os IPs dos servidores
set -a
source "$ENV_FILE"
set +a

SERVER_IP_VAR="SERVER${NODE_ID}_IP"
SERVER_IP="${!SERVER_IP_VAR:-}"

if [[ -z "$SERVER_IP" || "$SERVER_IP" == "ip${NODE_ID}" ]]; then
    echo "ERRO: configure ${SERVER_IP_VAR} no arquivo .env."
    exit 1
fi

GENESIS="$ROOT/besu/genesis.json"
DATA_DIR="$ROOT/besu/node${NODE_ID}/data"

for file in "$GENESIS" "$DATA_DIR/key" "$DATA_DIR/key.pub"; do
    if [[ ! -f "$file" ]]; then
        echo "ERRO: arquivo não encontrado: $file"
        exit 1
    fi
done

if ! docker info >/dev/null 2>&1; then
    echo "ERRO: Docker não está disponível."
    exit 1
fi

# Nó 1 será o bootnode dos demais
BOOTNODE=""

if [[ "$NODE_ID" != "1" ]]; then
    NODE1_IP="${SERVER1_IP:-}"

    if [[ -z "$NODE1_IP" || "$NODE1_IP" == "ip1" ]]; then
        echo "ERRO: configure SERVER1_IP no arquivo .env."
        exit 1
    fi

    NODE1_PUBLIC_KEY="$(tr -d '\r\n' < "$ROOT/besu/node1/data/key.pub")"
    NODE1_PUBLIC_KEY="${NODE1_PUBLIC_KEY#0x}"
    BOOTNODE="enode://${NODE1_PUBLIC_KEY}@${NODE1_IP}:30303"
fi

CONTAINER="besu-node${NODE_ID}"

docker rm -f "$CONTAINER" >/dev/null 2>&1 || true

ARGS=(
    --data-path="/besu/node${NODE_ID}/data"
    --genesis-file=/besu/genesis.json
    --p2p-host="$SERVER_IP"
    --p2p-port=30303
    --rpc-http-enabled
    --rpc-http-api=ETH,NET,QBFT
    --rpc-http-host=0.0.0.0
    --rpc-http-port=8545
    --host-allowlist=*
    --rpc-http-cors-origins=all
    --profile=ENTERPRISE
    --min-gas-price=0
    --revert-reason-enabled
)

if [[ "$NODE_ID" != "1" ]]; then
    ARGS+=(--bootnodes="$BOOTNODE")
fi

docker run -d \
    --name "$CONTAINER" \
    --restart unless-stopped \
    -p 8545:8545/tcp \
    -p 30303:30303/tcp \
    -p 30303:30303/udp \
    -v "$ROOT/besu:/besu" \
    hyperledger/besu:latest \
    "${ARGS[@]}"

echo "Nó ${NODE_ID} iniciado."
echo "IP anunciado: ${SERVER_IP}"
echo "RPC: http://localhost:8545"

if [[ -n "$BOOTNODE" ]]; then
    echo "Bootnode: ${BOOTNODE}"
fi
