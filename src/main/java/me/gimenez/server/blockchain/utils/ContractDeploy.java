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
import java.util.Arrays;
import java.util.List;

import static me.gimenez.util.Utility.CANCEL_WINDOW;
import static me.gimenez.util.Utility.CONFIRM_WINDOW;

public class ContractDeploy {
    public static int RETENTION_PERCENTAGE = 30;

    static void main() throws Exception {

        // Endereços impressos pelo CompanyWalletGenerator
        List<String> companies = Arrays.asList(
                "0x9906711a3fb53a771d0451ee65dec4a93099d341",
                "0xa73d6d80f28c52de118c2d0e6ace19c47f589b7c",
                "0x953b7fe731f1ae685336117f4bab71da34514eb8"
        );

        String password = System.getenv("COMPANY_WALLET_PASSWORD");

        if (password == null || password.isBlank()) {
            throw new IllegalStateException("COMPANY_WALLET_PASSWORD não configurada");
        }

        Credentials deployer = WalletUtils.loadCredentials(
                password,
                "data/server1/wallets/company.json"
        );

        System.out.println("passou aq1");
        StaticGasProvider gasProvider = new StaticGasProvider(BigInteger.ZERO, BigInteger.valueOf(4_000_000));

        Web3j web3j = Web3j.build(new HttpService("http://localhost:8545"));

        VaiJuntoToken token = VaiJuntoToken.deploy(
                web3j,
                deployer,
                gasProvider,
                companies
        ).send();
        System.out.println("passou aq1");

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
                BigInteger.valueOf(ContractDeploy.RETENTION_PERCENTAGE)
        ).send();

        reputation.configPayment(payment.getContractAddress()).send();

        System.out.println("Contrato implantado!");
        System.out.println("Endereço do Contrato de Token: " + token.getContractAddress());
        System.out.println("Endereço do Contrato de Payment: " + payment.getContractAddress());
        System.out.println("Endereço do Contrato de Reputation: " + reputation.getContractAddress());
        System.out.println("Deployer: " + deployer.getAddress());
    }
}
