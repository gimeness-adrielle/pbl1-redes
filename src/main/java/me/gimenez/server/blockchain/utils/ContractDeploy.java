package me.gimenez.server.blockchain.utils;

import me.gimenez.server.blockchain.contracts.Payment;
import me.gimenez.server.blockchain.contracts.Reputation;
import me.gimenez.server.blockchain.contracts.VaiJuntoToken;
import me.gimenez.util.Utility.*;
import org.web3j.crypto.Credentials;
import org.web3j.crypto.WalletUtils;
import org.web3j.protocol.Web3j;
import org.web3j.protocol.http.HttpService;
import org.web3j.tx.gas.StaticGasProvider;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.List;

import static me.gimenez.util.Utility.*;

public class ContractDeploy {
    public static int RETENTION_PERCENTAGE = 30;

    public static void main(String[] args) throws Exception {
        String password = System.getenv("COMPANY_WALLET_PASSWORD");

        if (password == null || password.isBlank()) {
            throw new IllegalStateException(
                    "COMPANY_WALLET_PASSWORD não configurada"
            );
        }

        String rpcUrl = getEnvOrDefault("BESU_RPC_URL", "http://localhost:8545");

        List<Credentials> companyWallets = List.of(
                WalletUtils.loadCredentials(
                        password, "data/server1/wallets/company.json"),
                WalletUtils.loadCredentials(
                        password, "data/server2/wallets/company.json"),
                WalletUtils.loadCredentials(
                        password, "data/server3/wallets/company.json")
        );

        List<String> companies = companyWallets.stream()
                .map(Credentials::getAddress)
                .toList();

        Credentials deployer = companyWallets.getFirst();

        Web3j web3j = Web3j.build(new HttpService(rpcUrl));

        try {
            StaticGasProvider gasProvider = new StaticGasProvider(BigInteger.ZERO, BigInteger.valueOf(4_000_000));

            System.out.println("Implantando contratos na rede...");
            System.out.println("RPC: " + rpcUrl);
            System.out.println("Deployer: " + deployer.getAddress());

            VaiJuntoToken token = VaiJuntoToken.deploy(
                    web3j,
                    deployer,
                    gasProvider,
                    companies
            ).send();

            Reputation reputation = Reputation.deploy(
                    web3j,
                    deployer,
                    gasProvider
            ).send();

            Payment payment = Payment.deploy(
                    web3j,
                    deployer,
                    gasProvider,
                    token.getContractAddress(),
                    reputation.getContractAddress(),
                    BigInteger.valueOf(CANCEL_WINDOW),
                    BigInteger.valueOf(CONFIRM_WINDOW),
                    BigInteger.valueOf(RETENTION_PERCENTAGE)
            ).send();

            reputation.configPayment(payment.getContractAddress()).send();

            // Salva os endereços para a configuração dos servidores.
            Path envPath = Path.of(".env");

            String env = """
                # Endereços dos contratos
                TOKEN_CONTRACT_ADDRESS=%s
                PAYMENT_CONTRACT_ADDRESS=%s
                REPUTATION_CONTRACT_ADDRESS=%s
                """.formatted(
                    token.getContractAddress(),
                    payment.getContractAddress(),
                    reputation.getContractAddress()
            );

            Files.writeString(
                    envPath,
                    env,
                    StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE,
                    StandardOpenOption.APPEND
            );

            System.out.println();
            System.out.println("Contratos implantados e configurados!");
            System.out.println("Token: " + token.getContractAddress());
            System.out.println("Payment: " + payment.getContractAddress());
            System.out.println("Reputation: " + reputation.getContractAddress());
            System.out.println("Empresas autorizadas: " + companies);
            System.out.println("Endereços salvos em .env");

        } finally {
            web3j.shutdown();
        }
    }
}
