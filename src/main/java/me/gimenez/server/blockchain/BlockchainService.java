package me.gimenez.server.blockchain;

import org.springframework.stereotype.Service;
import org.web3j.protocol.Web3j;
import org.web3j.protocol.http.HttpService;

import java.io.IOException;
import java.math.BigInteger;

@Service
public class BlockchainService {

    private final Web3j web3;

    public BlockchainService() {
        this.web3 = Web3j.build(new HttpService());
    }

    public BigInteger getBlockNumber() throws IOException {
        return web3.ethBlockNumber()
                .send()
                .getBlockNumber();
    }

}
