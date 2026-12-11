#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

NODE_ID="${1:-}"
if [[ "$NODE_ID" != "1" && "$NODE_ID" != "2" && "$NODE_ID" != "3" ]]; then
    echo "Uso: $0 <1|2|3>"; exit 1
fi

ENV_FILE="$ROOT/.env"
[[ -f "$ENV_FILE" ]] || { echo "ERRO: .env não encontrado."; exit 1; }
set -a; source "$ENV_FILE"; set +a

NETWORK="vaijunto_besu_net"

# Lê IP e portas de um nó qualquer (portas têm padrão se não estiverem no .env)
ip_of()  { local v="SERVER${1}_IP";      echo "${!v:-}"; }
p2p_of() { local v="BESU_P2P_PORT${1}";  echo "${!v:-30303}"; }
rpc_of() { local v="BESU_RPC_PORT${1}";  echo "${!v:-8545}"; }

SERVER_IP="$(ip_of "$NODE_ID")"
P2P_PORT="$(p2p_of "$NODE_ID")"
RPC_PORT="$(rpc_of "$NODE_ID")"

if [[ -z "$SERVER_IP" || "$SERVER_IP" == ip* || "$SERVER_IP" == "127.0.0.1" ]]; then
    echo "ERRO: configure SERVER${NODE_ID}_IP com o IP real da máquina (não use 127.0.0.1)."
    exit 1
fi

GENESIS="$ROOT/besu/genesis.json"
for file in "$GENESIS" "$ROOT/besu/node${NODE_ID}/data/key" "$ROOT/besu/node${NODE_ID}/data/key.pub"; do
    [[ -f "$file" ]] || { echo "ERRO: arquivo não encontrado: $file"; exit 1; }
done

docker info >/dev/null 2>&1 || { echo "ERRO: Docker não está disponível."; exit 1; }

# Bootnodes = os outros dois nós (não depende só do nó 1 nem de discovery)
BOOTNODES=()
for OTHER in 1 2 3; do
    [[ "$OTHER" == "$NODE_ID" ]] && continue
    OTHER_IP="$(ip_of "$OTHER")"
    if [[ -z "$OTHER_IP" || "$OTHER_IP" == ip* ]]; then
        echo "ERRO: configure SERVER${OTHER}_IP no .env."; exit 1
    fi
    PUB="$(tr -d '\r\n' < "$ROOT/besu/node${OTHER}/data/key.pub")"
    PUB="${PUB#0x}"
    BOOTNODES+=("enode://${PUB}@${OTHER_IP}:$(p2p_of "$OTHER")")
done
BOOTNODES_CSV="$(IFS=,; echo "${BOOTNODES[*]}")"

# Rede local da máquina (o servidor da empresa entra nela para falar com o Besu)
docker network inspect "$NETWORK" >/dev/null 2>&1 || docker network create "$NETWORK" >/dev/null

CONTAINER="besu-node${NODE_ID}"
docker rm -f "$CONTAINER" >/dev/null 2>&1 || true

docker run -d \
    --name "$CONTAINER" \
    --network "$NETWORK" \
    --restart unless-stopped \
    -p "${RPC_PORT}:${RPC_PORT}/tcp" \
    -p "${P2P_PORT}:${P2P_PORT}/tcp" \
    -p "${P2P_PORT}:${P2P_PORT}/udp" \
    -v "$ROOT/besu:/besu" \
    hyperledger/besu:latest \
    --data-path="/besu/node${NODE_ID}/data" \
    --genesis-file=/besu/genesis.json \
    --nat-method=NONE \
    --p2p-host="$SERVER_IP" \
    --p2p-port="$P2P_PORT" \
    --bootnodes="$BOOTNODES_CSV" \
    --rpc-http-enabled \
    --rpc-http-api=ETH,NET,QBFT \
    --rpc-http-host=0.0.0.0 \
    --rpc-http-port="$RPC_PORT" \
    --host-allowlist='*' \
    --rpc-http-cors-origins=all \
    --profile=ENTERPRISE \
    --min-gas-price=0 \
    --revert-reason-enabled

echo "Nó ${NODE_ID} iniciado. P2P ${SERVER_IP}:${P2P_PORT} | RPC http://localhost:${RPC_PORT}"