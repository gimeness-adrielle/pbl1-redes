package me.gimenez.domain.dto;

import java.util.UUID;

public record Request(
        String type,
        Object data
) {

    public record PaymentContract(
            UUID reservationId,
            int segmentIdx
    ) {}

    public record RateUser(
            UUID reservationId,
            int segmentIdx,
            int rating
    ) {}

    public record ReportUser(
            UUID reservationId,
            int segmentIdx,
            int category,
            String description
    ) {}
}
