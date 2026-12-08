package me.gimenez.server.socket;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import me.gimenez.domain.dto.Request;
import me.gimenez.domain.dto.Response;
import me.gimenez.server.blockchain.BlockchainService;
import me.gimenez.server.blockchain.PaymentService;
import me.gimenez.server.blockchain.ReputationService;
import me.gimenez.server.exceptions.CommunicationErrorException;
import me.gimenez.server.exceptions.InvalidUserException;
import me.gimenez.domain.models.User;
import me.gimenez.domain.dto.LoginRequest;
import me.gimenez.domain.dto.RegisterRequest;
import me.gimenez.domain.models.UserType;
import me.gimenez.server.reservations.ReservationService;
import me.gimenez.server.rides.RideService;
import me.gimenez.server.user.AuthService;

import java.io.*;
import java.math.BigInteger;
import java.net.Socket;
import java.util.UUID;

@Slf4j
@RequiredArgsConstructor
public class ClientHandler implements Runnable {
    private final Socket clientSocket;
    private PrintWriter out;
    private final ObjectMapper mapper;

    private final AuthService authService;
    private final RideService rideService;
    private final ReservationService reservationService;
    private final ReputationService reputationService;
    private final BlockchainService blockchainService;
    private final PaymentService paymentService;

    private DriverHandler driverHandler;
    private PassengerHandler passengerHandler;

    private User currentUser;

    @Override
    public void run(){
        try {
            out = new PrintWriter(clientSocket.getOutputStream(), true);
            BufferedReader in = new BufferedReader(new InputStreamReader(clientSocket.getInputStream()));

            String json;

            while ((json = in.readLine()) != null) {
                try{
                    Request request = mapper.readValue(json, Request.class);
                    handleRequest(request);
                } catch (RuntimeException e){
                    log.error("Falha ao processar requisição do cliente", e);
                    sendResponse(Response.error("Não foi possível concluir a operação. Tente novamente."));
                }
            }

        } catch (IOException e) {
            log.warn("Conexão com o cliente encerrada: {}", e.getMessage());
        } finally{
            try {
                clientSocket.close();
            } catch (IOException e) {
                log.warn("Erro ao fechar conexão com o cliente: {}", e.getMessage());
            }
            System.out.println("Client disconnected.");
        }
    }

    void sendResponse (Response response) {
        try {
            String json = mapper.writeValueAsString(response);
            out.println(json);
        } catch (JsonProcessingException e) {
            throw new CommunicationErrorException("Erro na comunicação de rede com o cliente." + e);
        }
    }

    private void handleRequest(Request request){
        switch (request.type()){
            case "LOGIN":
                handleLogin(request);
                break;

            case "REGISTER":
                handleRegister(request);
                break;

            case "GET_BALANCE":
                handleGetBalance();
                break;

            case "GET_USER_NAME":
                handleGetUserName(request);
                break;

            default:
                handleAuthenticatedRequest(request);
        }
    }

    private void handleLogin (Request request) {
        LoginRequest loginRequest = mapper.convertValue(request.data(), LoginRequest.class);

        try {
            currentUser = authService.login(loginRequest);
        } catch (InvalidUserException e){
            sendResponse(Response.error(e.getMessage()));
            return;
        }

        if (currentUser.userType() == UserType.DRIVER) {
            driverHandler = new DriverHandler(mapper, rideService, paymentService, reputationService, this, currentUser);
        } else {
            passengerHandler = new PassengerHandler(
                    mapper, this, rideService, reservationService, paymentService, reputationService, currentUser);
        }

        sendResponse(Response.ok("Login realizado com sucesso!", currentUser.userType()));
    }

    private void handleRegister (Request request)  {
        RegisterRequest registerRequest = mapper.convertValue(request.data(), RegisterRequest.class);
        authService.register(registerRequest);
        sendResponse(new Response("CREATED", "Nova conta registrada com sucesso.", null));
    }

    private void handleAuthenticatedRequest(Request request) {
        if (currentUser == null) {
            sendResponse(Response.error("Usuário não autenticado."));
            return;
        }

        if (currentUser.userType() == UserType.DRIVER) {
            driverHandler.handle(request);
            return;
        }

        passengerHandler.handle(request);
    }

    private void handleGetBalance(){
        BigInteger balance = blockchainService.balanceOf(currentUser.walletAddress());
        if (balance == null){
            sendResponse(Response.error("Não foi possível consultar o saldo."));
            return;
        }
        sendResponse(Response.ok("Consulta de saldo realizada com sucesso.", balance));
    }

    private void handleGetUserName(Request request){
        UUID userId = mapper.convertValue(request.data(), UUID.class);
        String name = authService.getUserName(userId);

        sendResponse(Response.ok("Nome do usuário lido com sucesso.", currentUser.name()));
    }
}
