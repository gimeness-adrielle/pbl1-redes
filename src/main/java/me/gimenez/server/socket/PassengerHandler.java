package me.gimenez.server.socket;

import com.fasterxml.jackson.databind.ObjectMapper;
import me.gimenez.domain.dto.*;
import me.gimenez.domain.models.Segment;
import me.gimenez.server.blockchain.PaymentService;
import me.gimenez.server.blockchain.ReputationService;
import me.gimenez.server.blockchain.contracts.Reputation;
import me.gimenez.server.exceptions.PersistenceErrorException;
import me.gimenez.server.exceptions.ReservationNotCreatedException;
import me.gimenez.domain.models.Reservation;
import me.gimenez.domain.models.User;
import me.gimenez.server.reservations.ReservationService;
import me.gimenez.server.rides.RideService;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class PassengerHandler {
    private final ObjectMapper mapper;
    private final ClientHandler clientHandler;

    private final RideService rideService;
    private final ReservationService reservationService;
    private final PaymentService paymentService;
    private final ReputationService reputationService;

    private final User user;

    public PassengerHandler(ObjectMapper mapper,
                            ClientHandler clientHandler,
                            RideService rideService,
                            ReservationService reservationService,
                            PaymentService paymentService,
                            ReputationService reputationService,
                            User user) {
        this.mapper = mapper;
        this.clientHandler = clientHandler;
        this.rideService = rideService;
        this.reservationService = reservationService;
        this.paymentService = paymentService;
        this.reputationService = reputationService;
        this.user = user;
    }

    public void handle(Request request) {
        switch (request.type()){
            case "SEARCH_ITINERARY":
                handleSearchItinerary(request);
                break;

            case "RESERVE_ITINERARY":
                handleReserveItinerary(request);
                break;

            case "LIST_RESERVATIONS":
                handleListReservations("ALL");
                break;

            case "LIST_ONGOING_RESERVATIONS":
                handleListReservations("ONGOING");
                break;

            case "DELETE_RESERVATION":
                handleDeleteReservation(request);
                break;

            case "CONFIRM_PRESENCE":
                handleConfirmPresence(request);
                break;

            case "RELEASE_PAYMENT":
                handleReleasePayment(request);
                break;

            case "RATE_DRIVER":
                handleRateDriver(request);
                break;

            case "GET_REPUTATION":
                handleGetReputation();
                break;

            case "LIST_PRESENCE_PENDING_RESERVATIONS":
                handleListReservations("PRESENCE_PENDING");
                break;

            case "REPORT_DRIVER":
                handleReportDriver(request);
                break;
        }
    }

    private void handleSearchItinerary(Request request) {
        ItineraryDTO.Request itineraryRequest = mapper.convertValue(request.data(), ItineraryDTO.Request.class);

        List<ItineraryDTO.Response> itineraries = rideService.searchItinerary(itineraryRequest);
        List<ItineraryDTO.Response> responseData = new ArrayList<>();

        for (ItineraryDTO.Response i : itineraries) {
            List<String> driverWalletAddresses = i.segments().stream()
                    .map(Segment::getDriverWalletAddress)
                    .distinct()
                    .toList();

            List<ReputationSummary> driverReputations = reputationService.getSummaries(driverWalletAddresses);

            responseData.add(new ItineraryDTO.Response(
                    i.totalPrice(),
                    i.segments(),
                    driverReputations
            ));
        }

        clientHandler.sendResponse(new Response("OK", "Busca realizada com sucesso.", responseData));
    }

    private void handleReserveItinerary(Request request){
        ReservationDTO.Request reservationRequest = mapper.convertValue(request.data(), ReservationDTO.Request.class);

        try {
            reservationService.createReservation(reservationRequest.segments(), user);
        } catch (ReservationNotCreatedException e){
            clientHandler.sendResponse(Response.error(e.getMessage()));
            return;
        }
        clientHandler.sendResponse(Response.ok("Reserva realizada com sucesso!", null));
    }

    private void handleListReservations(String filter) {
        System.out.println("[SERVER] Iniciando listagem: " + filter);

        List<Reservation.Summary> reservations =
                reservationService.listAllUserReservations(user.id(), filter);

        System.out.println(
                "[SERVER] Listagem concluída. Reservas: " + reservations.size()
        );
        clientHandler.sendResponse(new Response("OK", "Busca realizada com sucesso.", reservations));
    }

    private void handleDeleteReservation(Request request) {
        try {
            reservationService.delete(mapper.convertValue(request.data(), UUID.class), user.id());
        } catch (Exception e){
            clientHandler.sendResponse(Response.error(e.getMessage()));
            return;
        }

        clientHandler.sendResponse(Response.ok("Sua reserva foi cancelada com sucesso!", null));
    }

    private void handleConfirmPresence(Request request) {
        Request.PaymentContract paymentContractRequest = mapper.convertValue(request.data(), Request.PaymentContract.class);
        try {
            paymentService.confirmPresence(paymentContractRequest.reservationId(), paymentContractRequest.segmentIdx(), user.id());
            clientHandler.sendResponse(Response.ok("Presença confirmada com sucesso!", null));
        } catch (Exception e) {
            clientHandler.sendResponse(Response.error(e.getMessage()));
        }
    }

    private void handleReleasePayment(Request request) {
        Request.PaymentContract paymentContractRequest = mapper.convertValue(request.data(), Request.PaymentContract.class);
        try {
            paymentService.releasePayment(paymentContractRequest.reservationId(), paymentContractRequest.segmentIdx(), user.id());
            clientHandler.sendResponse(Response.ok("Pagamento liberado com sucesso! Avalie o motorista.", null));
        } catch (Exception e) {
            clientHandler.sendResponse(Response.error(e.getMessage()));
        }
    }

    private void handleRateDriver(Request request) {
        Request.RateUser rateUserRequest = mapper.convertValue(request.data(), Request.RateUser.class);
        try {
            paymentService.rateDriver(rateUserRequest.reservationId(), rateUserRequest.segmentIdx(), user.id(), rateUserRequest.rating());
            clientHandler.sendResponse(Response.ok("Motorista avaliado com sucesso. Obrigado pela colaboração!", null));
        } catch (Exception e) {
            clientHandler.sendResponse(Response.error(e.getMessage()));
        }
    }

    private void handleReportDriver(Request request) {
        Request.ReportUser data = mapper.convertValue(request.data(), Request.ReportUser.class);
        try {
            paymentService.reportUser(data.reservationId(), data.segmentIdx(), user.id(), data.category(), data.description());
            clientHandler.sendResponse(Response.ok("Denúncia registrada com sucesso.", null));
        } catch (Exception e) {
            clientHandler.sendResponse(Response.error(e.getMessage()));
        }
    }

    private void handleGetReputation() {
        try {
            ReputationSummary reputationSummary = reputationService.getSummary(user.id());
            clientHandler.sendResponse(Response.ok("Reputação lida com sucesso!", reputationSummary));
        } catch (Exception e) {
            clientHandler.sendResponse(Response.error(e.getMessage()));
        }
    }
}
