package me.gimenez.client;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import me.gimenez.domain.dto.*;
import me.gimenez.domain.models.Reservation;
import me.gimenez.domain.models.Segment;

import java.math.BigInteger;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RequiredArgsConstructor
public class PassengerClient {
    private final Client client;
    private final ObjectMapper mapper;

    public List<ItineraryDTO.Response> searchItinerary(String origin, String destination, LocalDate date) {
        ItineraryDTO.Request request = new ItineraryDTO.Request(origin, destination, date);

        Response response = client.sendRequest("SEARCH_ITINERARY", request);

        return mapper.convertValue(response.data(), new TypeReference<>() {});
    }

    public Response reserveItinerary (List<Segment> segments){
        ReservationDTO.Request request = new ReservationDTO.Request(segments);

        return client.sendRequest("RESERVE_ITINERARY", request);
    }

    public List<Reservation.Summary> listReservations (String filter){
        filter = switch(filter){
            case "ALL" -> "LIST_RESERVATIONS";
            case "ONGOING" -> "LIST_ONGOING_RESERVATIONS";
            case "PRESENCE_PENDING" -> "LIST_PRESENCE_PENDING_RESERVATIONS";
            case "PRESENCE_CONFIRMED" -> "LIST_PRESENCE_CONFIRMED_RESERVATIONS";
            default -> throw new IllegalStateException("Filtro inválido: " + filter);
        };

        Response response = client.sendRequest(filter, null);

        if (!"OK".equals(response.status())) {
            throw new RuntimeException("Falha ao listar reservas: " + response.message());
        }

        return mapper.convertValue(response.data(), new TypeReference<>() {});
    }

    public Response deleteReservation (UUID reservationId){
        return client.sendRequest("DELETE_RESERVATION", reservationId);
    }

    public Response confirmPresence(UUID reservationId, int segmentIdx){
        return client.sendRequest("CONFIRM_PRESENCE", new Request.PaymentContract(reservationId, segmentIdx));
    }

    public Response releasePayment(UUID reservationId, int segmentIdx){
        return client.sendRequest("RELEASE_PAYMENT", new Request.PaymentContract(reservationId, segmentIdx));
    }

    public Response rateDriver(UUID reservationId, int segmentIdx, int rating){
        return client.sendRequest("RATE_DRIVER", new Request.RateUser(reservationId, segmentIdx, rating));
    }

    public Response reportDriver(UUID reservationId, int segmentIdx, int category, String description){
        return client.sendRequest("REPORT_DRIVER", new Request.ReportUser(reservationId, segmentIdx, category, description));
    }

    public BigInteger getBalance(){
        Response response = client.sendRequest("GET_BALANCE", null);
        return mapper.convertValue(response.data(), new TypeReference<>() {});
    }

    public ReputationSummary getReputation(){
        Response response = client.sendRequest("GET_REPUTATION", null);
        return mapper.convertValue(response.data(), new TypeReference<>() {});
    }
}
