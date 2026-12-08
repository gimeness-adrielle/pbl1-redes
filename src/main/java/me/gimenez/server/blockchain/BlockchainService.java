package me.gimenez.server.blockchain;

import me.gimenez.server.blockchain.contracts.Payment;
import me.gimenez.server.blockchain.contracts.Reputation;
import me.gimenez.server.blockchain.contracts.VaiJuntoToken;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.web3j.crypto.Credentials;
import org.web3j.protocol.Web3j;
import org.web3j.protocol.http.HttpService;
import org.web3j.tx.RawTransactionManager;
import org.web3j.tx.TransactionManager;
import org.web3j.tx.gas.ContractGasProvider;
import org.web3j.tx.gas.StaticGasProvider;
import org.web3j.tx.response.PollingTransactionReceiptProcessor;

import java.io.IOException;
import java.math.BigInteger;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

@Service
public class BlockchainService {

    private static final ContractGasProvider GAS = new StaticGasProvider(BigInteger.ZERO, BigInteger.valueOf(4_000_000));

    private final Web3j web3j;
    private final String tokenAddress;
    private final String paymentAddress;
    private final String reputationAddress;

    private final WalletService wallets;
    private final Map<String, ReentrantLock> locks = new ConcurrentHashMap<>();
    private volatile Long chainId;

    public BlockchainService(@Value("${BESU_RPC_URL:http://localhost:8545}") String rpcUrl,
                             @Value("${TOKEN_CONTRACT_ADDRESS}") String tokenAddress,
                             @Value("${PAYMENT_CONTRACT_ADDRESS}") String paymentAddress,
                             @Value("${REPUTATION_CONTRACT_ADDRESS}") String reputationAddress,
                             WalletService wallets) {
        this.web3j = Web3j.build(new HttpService(rpcUrl));
        this.tokenAddress = tokenAddress;
        this.paymentAddress = paymentAddress;
        this.reputationAddress = reputationAddress;
        this.wallets = wallets;
    }

    private TransactionManager txManager(Credentials c) throws IOException {
        return new RawTransactionManager(web3j, c, chainId(),
                new PollingTransactionReceiptProcessor(web3j, 1000, 60));
    }

    public BigInteger getBlockNumber() throws IOException {
        return web3j.ethBlockNumber().send().getBlockNumber();
    }

    private long chainId() {
        try {
            if (chainId == null) {
                chainId = web3j.ethChainId().send().getChainId().longValue();
            }
            return chainId;
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    // TOKEN CONTRACT INTEGRATION

    /** O contrato carregado com a chave de quem vai assinar. */
    public VaiJuntoToken tokenAs(Credentials c)  {
        try {
            return VaiJuntoToken.load(tokenAddress, web3j, txManager(c), GAS);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    public BigInteger balanceOf(String address) {
        try {
            return tokenAs(wallets.getCompanyWallet()).balanceOf(address).send();
        }catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    /** A empresa cria crédito para um usuário. */
    public void sendCredits(String toAddress, BigInteger valor) {
        Credentials company = wallets.getCompanyWallet();
        ReentrantLock lock = locks.computeIfAbsent(company.getAddress(), k -> new ReentrantLock());
        lock.lock();
        try {
            tokenAs(company).emitir(toAddress, valor).send();
        } catch (Exception e) {
            throw new RuntimeException(e);
        } finally {
            lock.unlock();
        }
    }

    // PAYMENT CONTRACT INTEGRATION

    public Payment paymentAs(Credentials c)  {
        try {
            return Payment.load(paymentAddress, web3j, txManager(c), GAS);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    public String paymentAddress() { return paymentAddress; }

    // REPUTATION CONTRACT INTEGRATION

    public Reputation reputationAs(Credentials c)  {
        try {
            return Reputation.load(reputationAddress, web3j, txManager(c), GAS);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    /** Locks the account to prevent concurrent access and executes the given action */
    public <T> T asAccount(Credentials c, Callable<T> action) throws Exception {
        ReentrantLock lock = locks.computeIfAbsent(c.getAddress(), k -> new ReentrantLock());
        lock.lock();
        try { return action.call(); } finally { lock.unlock(); }
    }
}
