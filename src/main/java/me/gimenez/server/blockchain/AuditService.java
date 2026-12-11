package me.gimenez.server.blockchain;

import me.gimenez.util.Bytes32;
import org.web3j.protocol.Web3j;
import org.web3j.protocol.http.HttpService;
import org.web3j.tx.ReadonlyTransactionManager;
import org.web3j.tx.gas.StaticGasProvider;
import org.web3j.utils.Numeric;

import java.math.BigInteger;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

import me.gimenez.server.blockchain.contracts.Payment;
import me.gimenez.server.blockchain.contracts.VaiJuntoToken;
import me.gimenez.server.blockchain.contracts.Reputation;

import static me.gimenez.util.ViewFormat.money;

public class AuditService {

    private final Web3j web3j;
    private final Payment payment;
    private final VaiJuntoToken token;
    private final Reputation reputation;

    private static final StaticGasProvider GAS =
            new StaticGasProvider(BigInteger.ZERO, BigInteger.valueOf(4_000_000));

    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss")
                    .withZone(ZoneId.systemDefault());

    public AuditService() {
        String rpc = System.getenv("BESU_RPC_URL");

        if (rpc == null || rpc.isBlank()) {
            throw new IllegalStateException("BESU_RPC_URL não configurada.");
        }

        String paymentAddress = System.getenv("PAYMENT_CONTRACT_ADDRESS");
        String tokenAddress = System.getenv("TOKEN_CONTRACT_ADDRESS");
        String reputationAddress = System.getenv("REPUTATION_CONTRACT_ADDRESS");

        if (paymentAddress == null || tokenAddress == null ||
                reputationAddress == null) {
            throw new IllegalStateException(
                    "Endereços dos contratos não configurados."
            );
        }

        web3j = Web3j.build(new HttpService(rpc));
        ReadonlyTransactionManager readOnly =
                new ReadonlyTransactionManager(web3j, "0x0000000000000000000000000000000000000000");

        payment = Payment.load(paymentAddress, web3j, readOnly, GAS);
        token = VaiJuntoToken.load(tokenAddress, web3j, readOnly, GAS);
        reputation = Reputation.load(reputationAddress, web3j, readOnly, GAS);
    }

    public void auditReservation(UUID reservationId) throws Exception {

        byte[] id = Bytes32.of(reservationId);

        var reservation = payment.reservation(id).send();

        BigInteger quantity = reservation.component4();
        BigInteger status = reservation.component2();

        System.out.println("\n========== AUDITORIA DO ITINERÁRIO ==========");
        System.out.println("ID: " + reservationId);
        System.out.println("Passageiro: " + reservation.component1());
        System.out.println("Status da reserva: " + reservationStatus(status));
        System.out.println("Quantidade de trechos: " + quantity);

        if (quantity.signum() == 0) {
            System.out.println(
                    "Nenhum trecho encontrado para este identificador."
            );
            return;
        }

        for (int i = 0; i < quantity.intValue(); i++) {

            var segment = payment.segment(
                    id, BigInteger.valueOf(i)
            ).send();

            System.out.println("\n--- Trecho " + (i + 1) + " ---");
            System.out.println("Motorista: " + segment.component1());
            System.out.println("Valor: " +
                    money(segment.component2()));
            System.out.println("Partida: " +
                    formatDate(segment.component3()));
            System.out.println("Chegada: " +
                    formatDate(segment.component4()));
            System.out.println("Status: " +
                    segmentStatus(segment.component5()));
        }

        System.out.println("\n========== FIM DA AUDITORIA ==========");
    }

    // ---------- AUDITORIA DE SALDO ----------

    public void auditBalance(String address) throws Exception {

        BigInteger balance = token.balanceOf(address).send();

        System.out.println("\n========== AUDITORIA DE SALDO ==========");
        System.out.println("Endereço: " + address);
        System.out.println("Saldo: " + money(balance));
        System.out.println("========================================");
    }

    // ---------- AUDITORIA DE USUÁRIO ----------

    public void auditUser(String address) throws Exception {

        BigInteger total = reputation.totalRecords(address).send();

        System.out.println("\n========== AUDITORIA DO USUÁRIO ==========");
        System.out.println("Endereço: " + address);
        System.out.println("Total de registros: " + total);

        if (total.signum() == 0) {
            System.out.println("Nenhum registro de reputação encontrado.");
            return;
        }

        for (int i = 0; i < total.intValue(); i++) {

            var record = reputation.record(
                    address,
                    BigInteger.valueOf(i)
            ).send();

            System.out.println("\n--- Registro " + (i + 1) + " ---");
            System.out.println("Tipo: " + reputationType(record.component1()));
            System.out.println("Autor: " + record.component2());
            System.out.println("Código/Nota: " + record.component3());
            System.out.println("Reserva: " +
                    Numeric.toHexString(record.component4()));
            System.out.println("Data: " + formatDate(record.component5()));
            System.out.println("Descrição: " + record.component6());
        }

        System.out.println("\n========== FIM DA AUDITORIA ==========");
    }

    private String formatDate(BigInteger timestamp) {
        return DATE_FORMAT.format(
                Instant.ofEpochSecond(timestamp.longValue())
        );
    }

    private String reservationStatus(BigInteger status) {
        return switch (status.intValue()) {
            case 0 -> "Inexistente";
            case 1 -> "Pendente";
            case 2 -> "Confirmada";
            case 3 -> "Desfeita";
            default -> "Desconhecido (" + status + ")";
        };
    }

    private String segmentStatus(BigInteger status) {
        return switch (status.intValue()) {
            case 0 -> "Travado";
            case 1 -> "Pagamento confirmado";
            case 2 -> "Pago sem confirmação";
            case 3 -> "Reembolsado";
            case 4 -> "Presença confirmada";
            default -> "Desconhecido (" + status + ")";
        };
    }

    private String reputationType(BigInteger type) {
        return switch (type.intValue()) {
            case 0 -> "Avaliação";
            case 1 -> "Cancelamento tardio";
            case 2 -> "Não confirmado";
            case 3 -> "Denúncia";
            default -> "Desconhecido (" + type + ")";
        };
    }

    public void close() {
        try {
            web3j.shutdown();
        } catch (Exception e) {
            System.err.println("Erro ao encerrar conexão com Besu: " +
                    e.getMessage());
        }
    }
}
