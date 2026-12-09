import me.gimenez.server.blockchain.contracts.VaiJuntoToken;
import org.junit.jupiter.api.*;
import org.web3j.crypto.Credentials;
import org.web3j.crypto.Keys;
import org.web3j.protocol.Web3j;
import org.web3j.protocol.http.HttpService;
import org.web3j.tx.RawTransactionManager;
import org.web3j.tx.ReadonlyTransactionManager;
import org.web3j.tx.TransactionManager;
import org.web3j.tx.gas.ContractGasProvider;
import org.web3j.tx.gas.StaticGasProvider;
import org.web3j.tx.response.PollingTransactionReceiptProcessor;

import java.math.BigInteger;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class VaiJuntoTokenBlockchainTest {

    static final String NODE1 = "http://host.docker.internal:8545";
    static final String NODE2 = "http://host.docker.internal:8546";
    static final long CHAIN_ID = 2026;

    // Rede privada: gás de preço zero; limite alto o bastante para o deploy
    static final ContractGasProvider GAS = new StaticGasProvider(BigInteger.ZERO, BigInteger.valueOf(4_000_000));

    static Web3j web3j1, web3j2;
    static Credentials empresa1, empresa2, empresa3, ana, bruno;
    static VaiJuntoToken token;

    @BeforeAll
    static void setup() throws Exception {
        web3j1 = Web3j.build(new HttpService(NODE1));
        web3j2 = Web3j.build(new HttpService(NODE2));

        // Se o Besu não estiver no ar, o teste é ignorado em vez de falhar
        boolean up;
        try {
            web3j1.ethBlockNumber().send();
            up = true;
        } catch (Exception e) {
            up = false;
        }
        Assumptions.assumeTrue(up, "Nó Besu inacessível em " + NODE1);

        empresa1 = Credentials.create(Keys.createEcKeyPair());
        empresa2 = Credentials.create(Keys.createEcKeyPair());
        empresa3 = Credentials.create(Keys.createEcKeyPair());
        ana = Credentials.create(Keys.createEcKeyPair());
        bruno = Credentials.create(Keys.createEcKeyPair());

        token = VaiJuntoToken.deploy(
                web3j1,
                txManager(web3j1, empresa1),
                GAS,
                List.of(empresa1.getAddress(), empresa2.getAddress(), empresa3.getAddress())
        ).send();

        System.out.println("Contrato implantado em: " + token.getContractAddress());
    }

    // ---------- auxiliares ----------

    static TransactionManager txManager(Web3j web3j, Credentials c) {
        // consulta o recibo a cada 1s (o padrão do web3j é 15s, deixaria o teste lento)
        return new RawTransactionManager(web3j, c, CHAIN_ID,
                new PollingTransactionReceiptProcessor(web3j, 1000, 40));
    }

    /** O mesmo contrato, mas assinando como o usuário informado (msg.sender = ele). */
    static VaiJuntoToken as(Credentials c) {
        return VaiJuntoToken.load(token.getContractAddress(), web3j1, txManager(web3j1, c), GAS);
    }

    static BigInteger balance(Credentials c) throws Exception {
        return token.balanceOf(c.getAddress()).send();
    }

    // ---------- testes ----------

    @Test @Order(1)
    void shouldAuthorizeCompaniesAndNotAuthorizeUsers () throws Exception {
        // O contrato associa um endereço à um valor booleano que verifica se a empresa está autorizada (true) ou não (false).
        assertTrue(token.empresas(empresa1.getAddress()).send());
        assertTrue(token.empresas(empresa3.getAddress()).send());
        assertFalse(token.empresas(ana.getAddress()).send());  // Como a Ana é usuário, não deve ser autorizada no contrato.
    }

    @Test @Order(2)
    void shouldSendCredits_whenTheRequestIsFromACompany() throws Exception {
        // A empresa1 consegue sendCredits uma quantia de tokens na conta de um usuário.
        token.emitir(ana.getAddress(), BigInteger.valueOf(10_000)).send(); // 100,00
        assertEquals(BigInteger.valueOf(10_000), balance(ana)); // Saldo atualizado corretamente
    }

    @Test @Order(3)
    void shouldTransferCredits_whenAUserTransferToOther() throws Exception {
        // Carrega o contrato configurado com as credenciais de Ana e transfere tokens para Bruno.
        as(ana).transfer(bruno.getAddress(), BigInteger.valueOf(2_500)).send();
        assertEquals(BigInteger.valueOf(7_500), balance(ana));
        assertEquals(BigInteger.valueOf(2_500), balance(bruno));
    }

    @Test @Order(4)
    void shouldNotSendCredits_whenTheRequestIsFromAUser() throws Exception {
        // Bruno assina transação pra sendCredits tokens para sua própria carteira mas o contrato não permite.
        assertThrows(Exception.class, () ->
                as(bruno).emitir(bruno.getAddress(), BigInteger.valueOf(1_000_000)).send());
        assertEquals(BigInteger.valueOf(2_500), balance(bruno)); // Saldo não mudou.
    }

    @Test @Order(5)
    void shouldNotSpendCredits_whenThereIsNoBalance() throws Exception {
        assertThrows(Exception.class, () ->
                as(bruno).transfer(ana.getAddress(), BigInteger.valueOf(999_999)).send());
        assertEquals(BigInteger.valueOf(2_500), balance(bruno));
    }

    @Test @Order(6)
    void shouldReplicateState_whenReadOnTheOtherBesuNode() throws Exception {
        Thread.sleep(3000); // Tempo para o nó 2 importar o último bloco
        // leitura pura, feita direto no nó 2 (conta só de leitura, sem chave)
        VaiJuntoToken viaNode2 = VaiJuntoToken.load(
                token.getContractAddress(),
                web3j2,
                new ReadonlyTransactionManager(web3j2, ana.getAddress()), // read-only, não precisa assinar transações.
                GAS
        );
        assertEquals(balance(ana), viaNode2.balanceOf(ana.getAddress()).send());
        assertEquals(balance(bruno), viaNode2.balanceOf(bruno.getAddress()).send());
    }
}