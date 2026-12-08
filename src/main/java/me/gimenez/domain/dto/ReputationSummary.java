package me.gimenez.domain.dto;

import java.math.BigDecimal;
import java.math.BigInteger;

public record ReputationSummary(
        BigDecimal averageGrade,
        BigInteger totalEvaluations,
        BigInteger lateCancellations,
        BigInteger unconfirmedTrips,
        BigInteger reportsReceived
) {}
