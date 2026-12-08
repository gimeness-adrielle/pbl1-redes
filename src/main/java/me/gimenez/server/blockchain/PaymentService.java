package me.gimenez.server.blockchain;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import me.gimenez.domain.models.Reservation;
import me.gimenez.domain.models.Segment;
import me.gimenez.domain.models.User;
import me.gimenez.server.blockchain.contracts.Payment;
import me.gimenez.server.blockchain.contracts.VaiJuntoToken;
import me.gimenez.server.exceptions.BlockchainOperationException;
import me.gimenez.server.exceptions.PersistenceErrorException;
import me.gimenez.server.exceptions.ReservationNotCreatedException;
import me.gimenez.util.Bytes32;
import me.gimenez.util.TimeUtil;
import org.springframework.stereotype.Service;
import org.web3j.crypto.Credentials;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ScheduledExecutorService;

@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentService {

    // Numerical value corresponding to the contract's enum for reservation status.
    private static final int PENDING = 1;
    private static final int CONFIRMED = 2;

    // Maximum value for uint256 in Solidity.
    private static final BigInteger MAX = BigInteger.TWO.pow(256).subtract(BigInteger.ONE);

    private final BlockchainService blockchain;
    private final WalletService walletService;

    /** Converts a price in reais to cents. */
    private static long cents(Segment s) {
        return BigDecimal.valueOf(s.getPrice()).movePointRight(2)
                .setScale(0, RoundingMode.HALF_UP).longValueExact();
    }

    /** Converts a LocalDateTime to an epoch timestamp. */
    private static long epoch(LocalDateTime t) {
        return t.atZone(TimeUtil.ZONE).toEpochSecond();
    }

    /** The funds are locked when a reservation is created. */
    public void lockFunds(UUID reservationId, User passenger, List<Segment> segments) {
        Credentials c = walletService.getUserWallet(passenger.id());

        List<Payment.SegmentInput> inputs = segments.stream()
                .map(s -> new Payment.SegmentInput(
                        s.getDriverWalletAddress(),
                        BigInteger.valueOf(cents(s)),
                        BigInteger.valueOf(epoch(s.getDepartureAt())),
                        BigInteger.valueOf(epoch(s.getArrivalAt()))))
                .toList();
        BigInteger total = BigInteger.valueOf(segments.stream().mapToLong(PaymentService::cents).sum());

        try {
            blockchain.asAccount(c, () -> {
                VaiJuntoToken token = blockchain.tokenAs(c);
                Payment payment = blockchain.paymentAs(c);

                // Check if the user has enough balance to cover the total cost of the reservation.
                if (token.balanceOf(c.getAddress()).send().compareTo(total) < 0) {
                    throw new ReservationNotCreatedException("Saldo insuficiente para esta reserva.");
                }

                // Autoriza o Payment uma única vez (valor máximo)
                if (token.allowance(c.getAddress(), blockchain.paymentAddress()).send().compareTo(total) < 0) {
                    var receipt = token.approve(blockchain.paymentAddress(), MAX).send();

                    if (!receipt.isStatusOK()) {
                        throw new ReservationNotCreatedException("A autorização de transferência dos tokens falhou.");
                    }
                }
                var receipt = payment.createReservation(Bytes32.of(reservationId), inputs).send();
                if (!receipt.isStatusOK()) {
                    throw new ReservationNotCreatedException("A transação de criação da reserva foi revertida.");
                }

                return null;
            });
        } catch (ReservationNotCreatedException e) {
            throw e;
        } catch (Exception e) {
            throw new ReservationNotCreatedException("Não foi possível realizar o pagamento.");
        }
    }

    /** After the reservation is created and committed, confirm it if it's pending. */
    public void confirmIfPending(UUID reservationId, UUID userId) {
        run(userId, (c, payment) -> {
            if (statusOf(payment, reservationId) == PENDING) {
                payment.confirmReservation(Bytes32.of(reservationId)).send();
            }
        });
    }

    /** If the reservation is pending and 2PC aborted, undo it, refunding 100% to the passenger. */
    public void undoIfPending(UUID reservationId, UUID userId) {
        run(userId, (c, payment) -> {
            if (statusOf(payment, reservationId) == PENDING) {
                payment.undoPaymentLock(Bytes32.of(reservationId)).send();
            }
        });
    }

    /** The passenger cancels the booking: the contract applies the refund policy
     * (retaining funds in the event of a late cancellation).
     */
    public void cancel(UUID reservationId, UUID userId) {
        run(userId, (c, payment) -> {
            byte[] id = Bytes32.of(reservationId);
            int n = payment.reservation(id).send().component4().intValue();      // Segments quantity
            long now = Instant.now().getEpochSecond();

            boolean allRefunded = true, cancelable = false;

            for (int i = 0; i < n; i++) {
                var s = payment.segment(id, BigInteger.valueOf(i)).send();
                int status = s.component5().intValue();
                log.info("cancel reserva={} idx={} status={} departure={} now={}", reservationId, i, status, s.component3().longValue(), now);
                if (status != 3) allRefunded = false;                       // 3 = Refunded
                if (status == 0 && s.component3().longValue() > now) cancelable = true;   // 0 = Held
            }

            if (allRefunded) return;    // Already refunded, nothing to do
            if (!cancelable) {
                throw new ReservationNotCreatedException("Não é possível cancelar: a viagem já começou.");
            }
            payment.cancelReservation(id).send();
        });
    }

    public void cancelRide(Reservation reservation, Set<UUID> rideSegmentIds, UUID driverId) {
        Credentials c = walletService.getUserWallet(driverId);
        byte[] id = Bytes32.of(reservation.id());
        List<Segment> segments = reservation.segments();
        long now = Instant.now().getEpochSecond();

        try {
            blockchain.asAccount(c, () -> {
                Payment payment = blockchain.paymentAs(c);
                // Reservations not recorded in the contract (older ones) or still pending: nothing to be done
                int reservationStatus = statusOf(payment, reservation.id());

                if (reservationStatus != CONFIRMED){
                    throw new BlockchainOperationException(
                            "A reserva não está confirmada na blockchain. Status: " + reservationStatus
                    );
                }

                boolean cancellationExecuted = false;

                for (int i = 0; i < segments.size(); i++) {
                    if (!rideSegmentIds.contains(segments.get(i).getId())) continue;

                    var s = payment.segment(id, BigInteger.valueOf(i)).send();

                    int status = s.component5().intValue();
                    long departure = s.component3().longValue();

                    log.info("cancelRide reserva={} trecho={} status={} departure={} now={}",
                            reservation.id(), i, status, departure, now
                    );

                    boolean isHeld = status == 0;
                    boolean hasNotDeparted = departure > now;

                    if (isHeld && hasNotDeparted) {
                        var receipt = payment.cancelRide(id, BigInteger.valueOf(i)).send();

                        BigInteger passengerBalance = blockchain.balanceOf(walletService.getUserWallet(reservation.passengerId()).getAddress());
                        BigInteger paymentBalance = blockchain.balanceOf(blockchain.paymentAddress());

                        log.info("Saldo passageiro: {}", passengerBalance);
                        log.info("Saldo contrato Payment: {}", paymentBalance);

                        if (!receipt.isStatusOK()) {
                            throw new BlockchainOperationException("A transação de cancelamento foi revertida.");
                        }

                        cancellationExecuted = true;
                        break;
                    }
                }

                if (!cancellationExecuted) {
                    throw new BlockchainOperationException("Nenhum trecho elegível para cancelamento foi encontrado na blockchain.");
                }

                return null;
            });
        } catch (Exception e) {
            log.error("Erro ao cancelar carona na blockchain. Reserva: {}", reservation.id(), e);
            throw new BlockchainOperationException("Falha ao cancelar carona na blockchain: " + e.getMessage(), e);
        }
    }

    public Segment.Status segmentStatusOf(UUID reservationId, int segmentIdx, UUID userId) {
        final int[] status = {0};
        run(userId, (c, payment) -> {
            var reservation = payment.reservation(
                    Bytes32.of(reservationId)
            ).send();

            BigInteger quantity = reservation.component4();

            System.out.println("Reservation ID: " + reservationId);
            System.out.println("Segment index: " + segmentIdx);
            System.out.println("Segments on-chain: " + quantity);

            if (segmentIdx < 0 ||
                    BigInteger.valueOf(segmentIdx).compareTo(quantity) >= 0) {
                throw new IllegalArgumentException(
                        "Índice de segmento inválido. Índice: "
                                + segmentIdx + ", quantidade on-chain: " + quantity
                );
            }

            status[0] = payment.segment(
                    Bytes32.of(reservationId),
                    BigInteger.valueOf(segmentIdx)
            ).send().component5().intValue();

        });

        return switch (status[0]) {
            case 0 -> Segment.Status.HELD;
            case 1 -> Segment.Status.PAYMENT_CONFIRMED;
            case 2 -> Segment.Status.PAID_WITHOUT_CONFIRMATION;
            case 3 -> Segment.Status.REFUNDED;
            case 4 -> Segment.Status.PRESENCE_CONFIRMED;
            default -> throw new PersistenceErrorException("Status desconhecido da reserva: " + status[0], null);
        };
    }

    public void confirmPresence(UUID reservationId, int segmentIdx, UUID userId) {
        byte[] id = Bytes32.of(reservationId);

        run(userId, (c, payment) -> {
            payment.confirmPresence(id, BigInteger.valueOf(segmentIdx)).send();
        });
    }

    public void releasePayment(UUID reservationId, int segmentIdx, UUID userId) {
        byte[] id = Bytes32.of(reservationId);

        run(userId, (c, payment) -> {
            payment.releasePayment(id, BigInteger.valueOf(segmentIdx)).send();
        });
    }

    public boolean releaseByDeadline(UUID reservationId, int segmentIdx, UUID userId) {
        try {
            Credentials wallet = walletService.getUserWallet(userId);
            Payment payment = blockchain.paymentAs(wallet);
            byte[] id = Bytes32.of(reservationId);
            BigInteger index = BigInteger.valueOf(segmentIdx);

            if (payment.reservation(id).send().component2().intValue() != 2) {
                return false;
            }

            var segment = payment.segment(id, index).send();
            int status = segment.component5().intValue();
            long deadline = segment.component4().longValue() + payment.confirmWindow().send().longValue();

            boolean pending = status == 0 || status == 4;
            boolean expired = Instant.now().getEpochSecond() > deadline;
            if (!pending || !expired) {
                return false;
            }

            payment.releasePaymentByDeadline(id, index).send();
            return true;
        } catch (Exception e) {
            throw new RuntimeException(e.getMessage(), e);
        }
    }

    public void rateDriver(UUID reservationId, int segmentIdx, UUID userId, int rating) {
        byte[] id = Bytes32.of(reservationId);

        run(userId, (c, payment) -> {
            payment.rate(id, BigInteger.valueOf(segmentIdx), BigInteger.valueOf(rating)).send();
        });
    }

    // Auxiliaries

    private interface Action { void exec(Credentials c, Payment payment) throws Exception; }

    private void run(UUID userId, Action action) {
        Credentials c = walletService.getUserWallet(userId);
        try {
            blockchain.asAccount(c, () -> {
                action.exec(c, blockchain.paymentAs(c)); return null;
            });
        } catch (Exception e) {
            throw new BlockchainOperationException("Falha de comunicação com a blockchain.", e);
        }
    }

    public void reportUser(UUID reservationId, int segmentIdx, UUID userId, int category, String description) {
        try {
            Credentials wallet = walletService.getUserWallet(userId);
            blockchain.paymentAs(wallet)
                    .report(Bytes32.of(reservationId), BigInteger.valueOf(segmentIdx),
                            BigInteger.valueOf(category), description == null ? "" : description)
                    .send();
        } catch (Exception e) {
            throw new BlockchainOperationException("Falha ao registrar denúncia: " + e.getMessage(), e);
        }
    }

    /** Returns the status of a reservation. */
    private int statusOf(Payment payment, UUID reservationId) throws Exception {
        return payment.reservation(Bytes32.of(reservationId)).send().component2().intValue();
    }
}