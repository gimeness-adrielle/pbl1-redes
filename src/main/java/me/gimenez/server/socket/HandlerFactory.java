package me.gimenez.server.socket;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import me.gimenez.server.auth.AuthService;
import me.gimenez.server.blockchain.BlockchainService;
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
    private final BlockchainService blockchainService;

    public ClientHandler createHandler(Socket clientSocket) {
        return new ClientHandler(
                clientSocket,
                mapper,
                authService,
                rideService,
                reservationService,
                blockchainService
        );
    }

}
