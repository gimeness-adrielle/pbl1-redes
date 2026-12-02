#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT/besu"

IMG="hyperledger/besu:latest"

USER_FLAG=""
if [[ "$(uname -s)" == "Linux" ]]; then
  USER_FLAG="--user $(id -u):$(id -g)"
fi

# Resto de execução anterior
rm -rf network

echo ">> Gerando chaves e genesis a partir de qbftConfigFile.json"
docker run --rm $USER_FLAG -v "$PWD":/besu --entrypoint sh "$IMG" -c "
  /opt/besu/bin/besu operator generate-blockchain-config \
    --config-file=/besu/qbftConfigFile.json \
    --to=/tmp/net \
    --private-key-file-name=key \
  && mkdir -p /besu/network \
  && cp -r /tmp/net/. /besu/network/"

cp network/genesis.json genesis.json

# Distribui uma chave para cada nó (a pasta de cada chave tem o nome do endereço)
i=1
for dir in network/keys/*/; do
  rm -rf "node$i/data"
  mkdir -p "node$i/data"
  cp "$dir/key"     "node$i/data/key"
  cp "$dir/key.pub" "node$i/data/key.pub"
  i=$((i+1))
done
echo ">> $((i-1)) chaves distribuídas"

# O enode é a chave pública do nó 1, sem o prefixo 0x
PUB="$(cat node1/data/key.pub)"; PUB="${PUB#0x}"

# Já está tudo copiado: a pasta temporária não é mais necessária
rm -rf network
echo ">> Pasta temporária network removida"

echo
echo ">> Coloque esta linha no seu .env:"
echo "BESU_BOOTNODE=enode://${PUB}@172.25.0.11:30303"