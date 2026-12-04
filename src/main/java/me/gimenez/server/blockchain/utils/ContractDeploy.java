package me.gimenez.server.blockchain.utils;

import me.gimenez.server.blockchain.contracts.VaiJuntoToken;
import org.web3j.crypto.Credentials;
import org.web3j.crypto.WalletUtils;
import org.web3j.protocol.Web3j;
import org.web3j.protocol.http.HttpService;
import org.web3j.tx.gas.StaticGasProvider;

import java.math.BigInteger;
import java.util.Arrays;
import java.util.List;

public class ContractDeploy {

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

        StaticGasProvider gasProvider = new StaticGasProvider(BigInteger.ZERO, BigInteger.valueOf(4_000_000));

        Web3j web3j = Web3j.build(new HttpService("http://localhost:8545"));

        VaiJuntoToken contract = VaiJuntoToken.deploy(
                web3j,
                deployer,
                gasProvider,
                companies
        ).send();

        System.out.println("Contrato implantado!");
        System.out.println("Endereço do Contrato: " + contract.getContractAddress());
        System.out.println("Deployer: " + deployer.getAddress());
    }
}
