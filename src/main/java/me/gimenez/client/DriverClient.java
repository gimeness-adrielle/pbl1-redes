package me.gimenez.client;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import me.gimenez.domain.dto.*;

import java.math.BigInteger;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@RequiredArgsConstructor
public class DriverClient {
    private final Client client;
    private final ObjectMapper mapper;

    public String publishRide(int seats, List<SegmentDTO.Request> segments) {
        RideDTO.Request request = new RideDTO.Request(segments, seats);
        return client.sendRequest("PUBLISH_RIDE", request).message();
    }

    public SegmentDTO.Request createSegmentRequest(
            String origin,
            String destination,
            double price,
            LocalDateTime departureAt,
            LocalDateTime arrivalAt
    ){
        return new SegmentDTO.Request(origin, destination, price, departureAt, arrivalAt);
    }

    public List<RideDTO.Response> getRidesByDriver(){
        Response response = client.sendRequest("LIST_RIDES", null);
        return mapper.convertValue(response.data(), new TypeReference<>() {});
    }

    public String deleteRide(UUID rideId){
        Response response = client.sendRequest("DELETE_RIDE", rideId);
        System.out.println("response: " + response);
        return response.message();
    }

    public BigInteger getBalance(){
        Response response = client.sendRequest("GET_BALANCE", null);
        return mapper.convertValue(response.data(), new TypeReference<>() {});
    }

    public List<DriverReservation> listReservations(){
        Response response = client.sendRequest("LIST_DRIVER_RESERVATIONS", null);
        return mapper.convertValue(response.data(), new TypeReference<>() {});
    }

    public String releasePendingPayments(){
        return client.sendRequest("RELEASE_PENDING_PAYMENTS", null).message();
    }

    public String reportPassenger(UUID reservationId, int segmentIdx, int category, String description){
        return client.sendRequest("REPORT_PASSENGER",
                new Request.ReportUser(reservationId, segmentIdx, category, description)).message();
    }

    public ReputationSummary getReputation(){
        Response response = client.sendRequest("GET_REPUTATION", null);
        return mapper.convertValue(response.data(), new TypeReference<>() {});
    }

    public Response getUserName(UUID userId) {
        return client.sendRequest("GET_USER_NAME", userId);
    }
}
