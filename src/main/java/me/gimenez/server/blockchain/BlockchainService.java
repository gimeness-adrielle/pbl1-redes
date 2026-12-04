package me.gimenez.server.blockchain;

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
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

@Service
public class BlockchainService {

    private static final ContractGasProvider GAS = new StaticGasProvider(BigInteger.ZERO, BigInteger.valueOf(4_000_000));

    private final Web3j web3j;
    private final String tokenAddress;
    private final WalletService wallets;
    private final Map<String, ReentrantLock> locks = new ConcurrentHashMap<>();
    private volatile Long chainId;

    public BlockchainService(@Value("${BESU_RPC_URL:http://localhost:8545}") String rpcUrl,
                             @Value("${TOKEN_CONTRACT_ADDRESS}") String tokenAddress,
                             WalletService wallets) {
        this.web3j = Web3j.build(new HttpService(rpcUrl));
        this.tokenAddress = tokenAddress;
        this.wallets = wallets;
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

    /** O contrato carregado com a chave de quem vai assinar. */
    private VaiJuntoToken tokenAs(Credentials c)  {
        TransactionManager tm = new RawTransactionManager(web3j, c, chainId(),
                new PollingTransactionReceiptProcessor(web3j, 1000, 40));
        return VaiJuntoToken.load(tokenAddress, web3j, tm, GAS);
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
}
