#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT/besu"

IMG="hyperledger/besu:latest"

rm -rf network

echo ">> Gerando chaves e genesis a partir de qbftConfigFile.json"
docker run --rm -v "$PWD":/besu "$IMG" operator generate-blockchain-config \
  --config-file=/besu/qbftConfigFile.json \
  --to=/besu/network \
  --private-key-file-name=key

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

# O enode é a chave pública do nó 1, sem o prefixo 0x
PUB="$(cat node1/data/key.pub)"; PUB="${PUB#0x}"
echo
echo ">> Coloque esta linha no seu .env:"
echo "BESU_BOOTNODE=enode://${PUB}@172.25.0.11:30303"