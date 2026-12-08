package me.gimenez.server.blockchain;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import me.gimenez.domain.dto.ReputationSummary;
import me.gimenez.server.blockchain.contracts.Reputation;
import me.gimenez.server.exceptions.BlockchainOperationException;
import org.springframework.stereotype.Service;
import org.web3j.crypto.Credentials;

import java.math.BigInteger;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class ReputationService {
    private static final BigInteger RATING = BigInteger.ZERO;
    private static final BigInteger LATE_CANCELLATION = BigInteger.ONE;
    private static final BigInteger NOT_CONFIRMED = BigInteger.TWO;
    private static final BigInteger REPORT = BigInteger.valueOf(3);

    private final WalletService walletService;
    private final BlockchainService blockchain;

    public ReputationSummary getSummaryByAddress(String address) {
        try {
            Reputation reputation = blockchain.reputationAs(walletService.getCompanyWallet());

            BigInteger sum = reputation.sumGrades(address).send();
            BigInteger rating = reputation.counter(address, RATING).send();
            BigInteger lateCancellations = reputation.counter(address, LATE_CANCELLATION).send();
            BigInteger notConfirmed = reputation.counter(address, NOT_CONFIRMED).send();
            BigInteger reports = reputation.counter(address, REPORT).send();

            BigDecimal average = BigDecimal.ZERO;
            if (rating.signum() > 0) {
                average = new BigDecimal(sum).divide(new BigDecimal(rating), 2, RoundingMode.HALF_UP);
            }

            return new ReputationSummary(average, rating, lateCancellations, notConfirmed, reports);
        } catch (Exception e) {
            throw new BlockchainOperationException("Erro ao consultar reputação.", e);
        }
    }

    public ReputationSummary getSummary(UUID userId) {
        return getSummaryByAddress(walletService.getUserWallet(userId).getAddress());
    }

    public List<ReputationSummary> getSummaries(List<String> addresses) {
        List<ReputationSummary> summaries = new ArrayList<>();

        for (String address : addresses) {
            try {
                summaries.add(getSummaryByAddress(address));
            } catch (BlockchainOperationException e) {
                log.warn("Reputação indisponível para {}: {}", address, e.getMessage());
            }
        }

        return summaries;
    }

}
