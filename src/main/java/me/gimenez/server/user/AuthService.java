package me.gimenez.server.user;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import me.gimenez.domain.models.UserType;
import me.gimenez.server.blockchain.BlockchainService;
import me.gimenez.server.blockchain.WalletService;
import me.gimenez.server.exceptions.EmailAlreadyExistsException;
import me.gimenez.server.exceptions.InvalidUserException;
import me.gimenez.server.exceptions.UserNotCreatedException;
import me.gimenez.domain.models.User;
import me.gimenez.domain.dto.LoginRequest;
import me.gimenez.domain.dto.RegisterRequest;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.math.BigInteger;
import java.util.UUID;

@RequiredArgsConstructor
@Service
@Slf4j
public class AuthService {

    private final UserRepository repository;
    private final WalletService walletService;
    private final BlockchainService blockchain;

    private static long initialCredit = 50000;

    public User login(LoginRequest request) {
        User user = repository.findUserByEmail(request.email())
                .orElseThrow(() -> new InvalidUserException("Usuário ou senha incorretos."));

        if (!user.password().equals(request.password())) {
            throw new InvalidUserException("Usuário ou senha incorretos.");
        }

        return user;
    }

    public synchronized void register(RegisterRequest request) {
        if (repository.existsByEmail(request.email())) {
            throw new EmailAlreadyExistsException("Este email já foi cadastrado.");
        }

        UUID id = UUID.randomUUID();
        String address = walletService.createUserWallet(id);

        User user = new User(id, request.email(), request.name(),
                request.password(), request.userType(), address);

        try {
            repository.save(user);
        } catch (IOException e) {
            throw new UserNotCreatedException("Não foi possível registrar o usuário: " + e);
        }

        // Crédito inicial só para passageiros
        if (user.userType() == UserType.PASSENGER) {
            try {
                blockchain.sendCredits(address, BigInteger.valueOf(50000));
            } catch (Exception e) {
                // O cadastro não pode depender do Besu estar no ar
                log.warn("Usuário {} criado, mas o crédito inicial falhou: {}", id, e.getMessage());
            }
        }
    }

    public String getUserName(UUID userId) {
        String name = repository.findNameById(userId);
        if (name == null){
            throw new InvalidUserException("Usuário não encontrado pelo ID informado.");
        }
        return name;
    }
}
