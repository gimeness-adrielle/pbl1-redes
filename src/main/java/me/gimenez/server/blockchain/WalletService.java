package me.gimenez.server.blockchain;

import lombok.Getter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.web3j.crypto.Credentials;
import org.web3j.crypto.WalletUtils;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Getter
@Service
public class WalletService {
    private final Path usersDir = Paths.get("data", "wallets", "users");
    private final Path companyFile = Paths.get("data", "wallets", "company.json");
    private final String password;

    private final Map<UUID, Credentials> cache = new ConcurrentHashMap<>();
    private volatile Credentials company;

    public WalletService(@Value("${COMPANY_WALLET_PASSWORD}") String password) {
        this.password = password;
    }

    /** Retorna a carteira da empresa. */
    public Credentials getCompanyWallet() {
        if (company == null) {
            try {
                company = WalletUtils.loadCredentials(password, companyFile.toFile());
            } catch (Exception e) {
                throw new IllegalStateException("Não foi possível abrir " + companyFile, e);
            }
        }
        return company;
    }

    /** Cria o keystore do usuário e devolve o endereço. Se já existir, só devolve o endereço. */
    public synchronized String createUserWallet(UUID userId) {
        try {
            Path target = usersDir.resolve(userId + ".json");
            if (!Files.exists(target)) {
                Files.createDirectories(usersDir);
                String gerado = WalletUtils.generateLightNewWalletFile(password, usersDir.toFile());
                Files.move(usersDir.resolve(gerado), target);
            }
            Credentials c = WalletUtils.loadCredentials(password, target.toFile());
            cache.put(userId, c);
            return c.getAddress();
        } catch (Exception e) {
            throw new IllegalStateException("Falha ao criar carteira do usuário " + userId, e);
        }
    }

    /** Credenciais do usuário, para assinar transações em nome dele. */
    public Credentials getUserWallet(UUID userId) {
        return cache.computeIfAbsent(userId, id -> {
            try {
                return WalletUtils.loadCredentials(password, usersDir.resolve(id + ".json").toFile());
            } catch (Exception e) {
                throw new IllegalStateException("Carteira não encontrada para " + id, e);
            }
        });
    }
}
