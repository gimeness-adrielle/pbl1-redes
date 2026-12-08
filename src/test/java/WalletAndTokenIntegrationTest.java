import me.gimenez.server.blockchain.BlockchainService;
import me.gimenez.server.blockchain.WalletService;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class WalletAndTokenIntegrationTest {

    private WalletService wallets;
    private BlockchainService chain;

    @BeforeEach
    public void setup() {
        String password = System.getenv("COMPANY_WALLET_PASSWORD");
        String token = System.getenv("TOKEN_CONTRACT_ADDRESS");
        String payment = System.getenv("PAYMENT_CONTRACT_ADDRESS");
        Assumptions.assumeTrue(password != null && token != null,
                "Defina WALLET_PASSWORD e TOKEN_CONTRACT_ADDRESS");
        Assumptions.assumeTrue(Files.exists(Paths.get("data", "wallets", "company.json")),
                "Copie company.json para data/wallets/");

        wallets = new WalletService(password);
        chain = new BlockchainService("http://localhost:8545", token, payment, null, wallets);
    }

    @Test
    void shouldCreateWalletAndEmitCredits() throws Exception {
        UUID id = UUID.randomUUID();
        String address = wallets.createUserWallet(id);

        assertTrue(Files.exists(Paths.get("data", "wallets", "users", id + ".json")));
        assertEquals(address, wallets.createUserWallet(id));
        assertEquals(BigInteger.ZERO, chain.balanceOf(address));

        chain.sendCredits(address, BigInteger.valueOf(5000));
        assertEquals(BigInteger.valueOf(5000), chain.balanceOf(address));
    }

    @Test
    void shouldNotCollideEmissions_whenSimultaneousEmissionsAreMade() throws Exception {
        List<String> addresses = IntStream.range(0, 5)
                .mapToObj(i -> wallets.createUserWallet(UUID.randomUUID()))
                .toList();

        try (ExecutorService ex = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<Object>> futures = addresses.stream()
                    .map(a -> ex.submit(() -> {
                        chain.sendCredits(a, BigInteger.valueOf(100));
                        return null;
                    }))
                    .toList();
            for (Future<?> f : futures) f.get();
        }

        for (String a : addresses) {
            assertEquals(BigInteger.valueOf(100), chain.balanceOf(a));
        }
    }
}