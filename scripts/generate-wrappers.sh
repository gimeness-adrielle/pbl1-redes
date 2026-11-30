#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

CONTRATOS=("VaiJuntoToken")
SOLC_IMG="ethereum/solc:0.8.24"

mkdir -p target/contracts

for C in "${CONTRATOS[@]}"; do
  echo ">> Compilando $C (solc em Docker)"
  docker run --rm -v "$ROOT":/work "$SOLC_IMG" \
    @openzeppelin/contracts/=/work/blockchain/lib/openzeppelin/contracts/ \
    --allow-paths /work \
    --evm-version paris \
    --optimize --optimize-runs 200 \
    --abi --bin --overwrite \
    -o /work/target/contracts \
    /work/src/main/solidity/$C.sol

  echo ">> Gerando wrapper Java de $C"
    if command -v mvn >/dev/null 2>&1; then
      echo ">> Gerando wrapper Java de $C (gerador do web3j)"
      mvn -q test -Dtest=GenerateWrapperTest -Dwrapper.contract="$C"
      echo ">> Pronto. Confira src/main/java/me/gimenez/server/blockchain/contracts/"
    else
      echo ">> Maven não encontrado. Rode o GenerateWrapperTest separadamente com -Dwrapper.contract=$C"
    fi
done