package me.gimenez.server.socket;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import me.gimenez.server.user.AuthService;
import me.gimenez.server.blockchain.BlockchainService;
import me.gimenez.server.blockchain.PaymentService;
import me.gimenez.server.blockchain.ReputationService;
import me.gimenez.server.reservations.ReservationService;
import me.gimenez.server.rides.RideService;
import org.springframework.stereotype.Component;

import java.net.Socket;

@RequiredArgsConstructor
@Component
public class HandlerFactory {
    private final ObjectMapper mapper;
    private final AuthService authService;
    private final RideService rideService;
    private final ReservationService reservationService;
    private final ReputationService reputationService;
    private final BlockchainService blockchainService;
    private final PaymentService paymentService;

    public ClientHandler createHandler(Socket clientSocket) {
        return new ClientHandler(
                clientSocket,
                mapper,
                authService,
                rideService,
                reservationService,
                reputationService,
                blockchainService,
                paymentService
        );
    }

}
