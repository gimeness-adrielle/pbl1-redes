#!/usr/bin/env bash
# Regenera os wrappers Java dos contratos Solidity (src/main/solidity).
#
# Uso:
#   ./scripts/generate-wrappers.sh                    # todos os contratos de src/main/solidity
#   ./scripts/generate-wrappers.sh Payment Reputation # só os informados
#
# Requisitos: Docker (e Git; se não houver Git, usa uma imagem Docker). Precisa de internet.
# A biblioteca OpenZeppelin é baixada no início e SEMPRE removida no fim (mesmo com erro).
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

# Configurações
SOL_DIR="src/main/solidity"
OZ_VERSION="${OZ_VERSION:-v5.0.2}"
OZ_DIR="blockchain/lib/openzeppelin"
OUT_DIR="target/contracts"
PACOTE="${PACOTE:-me.gimenez.server.blockchain.contracts}"
SOLC_IMG="${SOLC_IMG:-ethereum/solc:0.8.24}"
MAVEN_IMG="${MAVEN_IMG:-maven:3.9-eclipse-temurin-26}"

# Limpeza da biblioteca OpenZeppelin, mesmo em caso de erro
cleanup() {
  local codigo=$?
  echo
  echo ">> Limpeza: removendo a biblioteca OpenZeppelin"
  rm -rf "$ROOT/$OZ_DIR"
  rmdir "$ROOT/blockchain/lib" 2>/dev/null || true
  if [ "$codigo" -ne 0 ]; then
    echo ">> O script terminou com ERRO (código $codigo)." >&2
  fi
  exit "$codigo"
}
trap cleanup EXIT
trap 'exit 130' INT TERM    # Ctrl+C também passa pela limpeza

# ---------- verificações ----------
command -v docker >/dev/null 2>&1 || { echo "ERRO: Docker não encontrado." >&2; exit 1; }
docker info >/dev/null 2>&1       || { echo "ERRO: o Docker não está em execução." >&2; exit 1; }

# Em Linux, os contêineres rodam com o seu usuário para os arquivos não ficarem como root
USER_FLAG=()
if [[ "$(uname -s)" == "Linux" ]]; then
  USER_FLAG=(--user "$(id -u):$(id -g)")
  export HOST_UID="$(id -u)" HOST_GID="$(id -g)"
fi

CONTRATOS=("VaiJuntoToken" "Reputation" "Payment")

# Baixar OpenZeppelin
echo ">> Baixando OpenZeppelin $OZ_VERSION"
rm -rf "$OZ_DIR"
mkdir -p blockchain/lib
OZ_URL="https://github.com/OpenZeppelin/openzeppelin-contracts.git"
if command -v git >/dev/null 2>&1; then
  git clone --quiet --depth 1 --branch "$OZ_VERSION" "$OZ_URL" "$OZ_DIR"
else
  echo "   (git não encontrado; usando a imagem alpine/git)"
  docker run --rm ${USER_FLAG[@]+"${USER_FLAG[@]}"} -v "$ROOT/blockchain/lib":/git \
    alpine/git clone --quiet --depth 1 --branch "$OZ_VERSION" "$OZ_URL" openzeppelin
fi
[ -d "$OZ_DIR/contracts" ] || { echo "ERRO: o clone do OpenZeppelin não trouxe a pasta contracts/" >&2; exit 1; }

# Compilar contratos Solidity pelo Docker
# A pasta de saída é recriada para nunca misturar .abi e .bin de compilações diferentes.
rm -rf "$OUT_DIR"
mkdir -p "$OUT_DIR"

for C in "${CONTRATOS[@]}"; do
  [ -f "$SOL_DIR/$C.sol" ] || { echo "ERRO: $SOL_DIR/$C.sol não existe" >&2; exit 1; }
  echo ">> Compilando $C"
  docker run --rm ${USER_FLAG[@]+"${USER_FLAG[@]}"} -v "$ROOT":/work "$SOLC_IMG" \
    @openzeppelin/contracts/=/work/blockchain/lib/openzeppelin/contracts/ \
    --allow-paths /work \
    --evm-version paris \
    --optimize --optimize-runs 200 \
    --abi --bin --overwrite \
    -o /work/target/contracts \
    "/work/$SOL_DIR/$C.sol"
done

# Interfaces e contratos abstratos não têm bytecode: não geram wrapper
GERAR=()
for C in "${CONTRATOS[@]}"; do
    GERAR+=("$C")
done
[ "${#GERAR[@]}" -gt 0 ] || { echo "ERRO: nenhum contrato com bytecode para gerar" >&2; exit 1; }

# Gerar Wrappers Java pelo Docker com web3j
echo ">> Gerando wrappers: ${GERAR[*]}"
docker run --rm -i -e HOST_UID -e HOST_GID \
  -v "$ROOT":/work -v vaijunto-m2:/root/.m2 \
  "$MAVEN_IMG" sh -s -- "$PACOTE" "${GERAR[@]}" <<'INNER'
set -e
PACOTE="$1"; shift
cd /work

# Resolve o classpath do pom.xml (web3j etc.) sem compilar o projeto
mvn -q -B dependency:build-classpath -Dmdep.outputFile=/tmp/cp.txt

for C in "$@"; do
  echo "   wrapper de $C"
  java -cp "$(cat /tmp/cp.txt)" org.web3j.codegen.SolidityFunctionWrapperGenerator \
    -a "target/contracts/$C.abi" \
    -b "target/contracts/$C.bin" \
    -o src/main/java \
    -p "$PACOTE"
done

# Em Linux, devolve a propriedade dos arquivos ao seu usuário
if [ -n "${HOST_UID:-}" ]; then
  chown -R "$HOST_UID:$HOST_GID" src/main/java target
fi
INNER

PKG_DIR="src/main/java/${PACOTE//./\/}"
echo
echo ">> Pronto. Wrappers em $PKG_DIR:"
for C in "${GERAR[@]}"; do echo "   - $C.java"; done