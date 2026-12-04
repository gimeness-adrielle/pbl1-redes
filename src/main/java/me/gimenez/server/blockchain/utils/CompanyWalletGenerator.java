package me.gimenez.server.blockchain.utils;

import org.web3j.crypto.Credentials;
import org.web3j.crypto.WalletUtils;
import java.io.File;

public class CompanyWalletGenerator {
    public static void main(String[] args) throws Exception {
        String password = System.getenv("COMPANY_WALLET_PASSWORD");

        if (password == null || password.isBlank()) {
            throw new IllegalStateException(
                    "COMPANY_WALLET_PASSWORD não configurada"
            );
        }
        for (int i = 1; i <= 3; i++) {
            File dir = new File("data/server" + i + "/wallets");
            dir.mkdirs();
            String name = WalletUtils.generateLightNewWalletFile(password, dir);
            File generated = new File(dir, name);
            File destination = new File(dir, "company.json");
            generated.renameTo(destination);
            Credentials c = WalletUtils.loadCredentials(password, destination);
            System.out.println("server-" + i + " -> " + c.getAddress());
        }
    }
}