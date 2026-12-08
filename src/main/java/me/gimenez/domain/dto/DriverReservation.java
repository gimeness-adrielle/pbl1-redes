package me.gimenez.domain.dto;

import me.gimenez.domain.models.Segment;

import java.time.LocalDateTime;
import java.util.UUID;

public record DriverReservation(
        UUID reservationId,
        int segmentIdx,
        UUID passengerId,
        String origin,
        String destination,
        LocalDateTime departureAt,
        LocalDateTime arrivalAt,
        Segment.Status status
) {}