package me.gimenez.server.reservations;

import lombok.RequiredArgsConstructor;
import me.gimenez.domain.dto.ReservationDTO;
import me.gimenez.domain.models.*;
import me.gimenez.server.blockchain.PaymentService;
import me.gimenez.server.exceptions.NotFoundException;
import me.gimenez.server.exceptions.PersistenceErrorException;
import me.gimenez.server.exceptions.ReservationNotCreatedException;
import me.gimenez.server.rides.RideRepository;
import me.gimenez.server.transactions.TransactionCoordinatorService;
import me.gimenez.server.transactions.TransactionService;
import me.gimenez.util.LockService;
import me.gimenez.util.PeerProperties;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.locks.ReentrantLock;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static me.gimenez.util.Utility.CONFIRM_WINDOW;

@RequiredArgsConstructor
@Service
public class ReservationService {
    private final PeerProperties peerProperties;
    private final ReservationRepository reservationRepository;
    private final RideRepository rideRepository;
    private final TransactionCoordinatorService coordinatorService;
    private final LockService lockService;
    private final TransactionService transactionService;
    private final PaymentService paymentService;

    public Reservation createReservation(List<Segment> segments, User user) {
        Map<String, List<UUID>> segmentsByServer = segments.stream()
                .collect(Collectors.groupingBy(
                        Segment::getServerId,
                        Collectors.mapping(
                                Segment::getId,
                                Collectors.toList()
                        )
                ));

        UUID reservationId = UUID.randomUUID();

        List<UUID> mySegmentsIds = segmentsByServer.get(peerProperties.selfId());
        // If the booking transaction contains local segments.
        boolean hasLocalSegments = mySegmentsIds != null;

        boolean onlyLocalSegments = segmentsByServer.size() == 1 && hasLocalSegments;

        paymentService.lockFunds(reservationId, user, segments);

        Reservation localReservation = null;
        try {
            if (onlyLocalSegments) {
                localReservation = createLocalReservation(reservationId, mySegmentsIds, user);
            } else {
                ReservationDTO.Data data = new ReservationDTO.Data(reservationId, user.id(), segments);
                boolean success = coordinatorService.remoteCreateReservation(
                        segmentsByServer, hasLocalSegments, TransactionType.CREATE_RESERVATION, data);
                if (!success) {
                    paymentService.undoIfPending(reservationId, user.id());
                    return null;
                }
            }
        } catch (RuntimeException e) {
            paymentService.undoIfPending(reservationId, user.id());
            throw e;
        }

        Reservation reservation = onlyLocalSegments
                ? localReservation
                : buildReservation(reservationId, segments, user.id());
        paymentService.confirmIfPending(reservationId, user.id());
        return reservation;
    }

    private Reservation createLocalReservation(UUID reservationId, List<UUID> segmentIds, User user){
        List<ReentrantLock> locks = lockService.lock(segmentIds);

        try {
            List<Segment> currentSegments = rideRepository.findSegmentsById(segmentIds);
            if (currentSegments == null || !transactionService.checkAtomicity(currentSegments)) {
                throw new ReservationNotCreatedException("Não foi possível reservar o itinerário. Tente novamente mais tarde.");
            }

            Reservation reservation = new Reservation(reservationId, user.id(), currentSegments);

            for (Segment segment : currentSegments) {
                segment.setAvailableSeats(segment.getAvailableSeats() - 1);
            }

            rideRepository.saveAll();
            reservationRepository.save(reservation);

            return reservation;
        } catch (IOException e){
            throw new ReservationNotCreatedException("Não foi possível reservar o itinerário. Tente novamente mais tarde.");
        } finally {
            locks.forEach(ReentrantLock::unlock);
        }
    }

    public Reservation buildReservation(UUID reservationId, List<Segment> segments, UUID userId) {
        Reservation reservation = new Reservation(reservationId, userId , segments);
        try {
            reservationRepository.saveIfAbsent(reservation);
            return reservation;
        } catch (IOException e) {
            throw new ReservationNotCreatedException("Os assentos foram confirmados mas houve uma falha ao persistir o registro da reserva." + e);
        }
    }

    public List<Reservation.Summary> listAllUserReservations(UUID userId, String filter){
        List<Reservation> reservations = reservationRepository.findAllByPassengerId(userId);

        if (reservations.isEmpty()) { return List.of(); }

        LocalDateTime now = LocalDateTime.now();

        boolean PENDING_FILTER = "PRESENCE_PENDING".equals(filter) || "ONGOING".equals(filter);

        if (PENDING_FILTER) {
            reservations = reservations.stream()
                    .filter(r -> !r.segments().isEmpty()
                            && !now.isBefore(r.segments().getFirst().getDepartureAt())
                            && !now.isAfter(r.segments().getLast().getArrivalAt().plusHours(CONFIRM_WINDOW)))
                    .toList();
        }

        if ("PRESENCE_PENDING".equals(filter)) {
            reservations = reservations.stream()
                    .filter(r -> !r.segments().isEmpty())
                    .filter(r ->
                            IntStream.range(0, r.segments().size())
                                    .anyMatch(i ->
                                            paymentService.segmentStatusOf(r.id(), i, userId) == Segment.Status.HELD
                                    ))
                    .toList();
        }

        if ("PRESENCE_CONFIRMED".equals(filter)) {
            reservations = reservations.stream()
                    .filter(r -> !r.segments().isEmpty())
                    .filter(r ->
                            IntStream.range(0, r.segments().size())
                                    .anyMatch(i -> {
                                        System.out.println(
                                                "[SERVER] Consultando reserva " + r.id()
                                                        + ", trecho " + i
                                        );

                                        Segment.Status status =
                                                paymentService.segmentStatusOf(r.id(), i, userId);

                                        System.out.println(
                                                "[SERVER] Status recebido: " + status
                                        );

                                        return status == Segment.Status.PRESENCE_CONFIRMED;
                                    })
                    )
                    .toList();
        }

        return reservations.stream()
                .map(r -> new Reservation.Summary(r,
                IntStream.range(0, r.segments().size())
                        .mapToObj(i -> paymentService.segmentStatusOf(r.id(), i, userId))
                        .toList()
                ))
                .toList();
    }

    public void delete(UUID id, UUID userId){
        Reservation reservation = reservationRepository.getById(id);
        if (reservation == null || !reservation.passengerId().equals(userId)){
            throw new NotFoundException("Não foi possível encontrar essa reserva.");
        }

        paymentService.cancel(id, reservation.passengerId());

        Map<String, List<UUID>> segmentsByServer = reservation.segments().stream()
                .collect(Collectors.groupingBy(
                        Segment::getServerId,
                        Collectors.mapping(
                                Segment::getId,
                                Collectors.toList()
                        )
                ));

        List<UUID> mySegmentsIds = segmentsByServer.get(peerProperties.selfId());
        // If the reservation contains local segments.
        boolean hasLocalSegments = mySegmentsIds != null;

        // Only local reservation, so executes only local delete.
        if (segmentsByServer.size() == 1 && hasLocalSegments) {
            deleteLocalReservation(reservation);
            return;
        }

        ReservationDTO.Data reservationData = new ReservationDTO.Data(reservation.id(), reservation.passengerId(), reservation.segments());
        boolean success = coordinatorService
                .remoteCreateReservation(segmentsByServer, hasLocalSegments, TransactionType.CANCEL_RESERVATION, reservationData);

        if (!success) { return; }
        try {
            reservationRepository.delete(reservation.id());
        } catch (IOException e) {
            throw new ReservationNotCreatedException("Os assentos foram confirmados mas houve uma falha ao persistir o registro da reserva." + e);
        }
    }

    private void deleteLocalReservation (Reservation reservation){
        List<UUID> reservedSegments = reservation.segments().stream().map(Segment::getId).sorted().toList();
        List<ReentrantLock> locks = lockService.lock(reservedSegments);

        try {
            rideRepository.releaseSeatsInSegments(reservedSegments);
            reservationRepository.delete(reservation.id());
        } catch (IOException e) {
            throw new PersistenceErrorException("Não foi possível fazer cancelar a reserva.", e);
        } finally {
            locks.forEach(ReentrantLock::unlock);
        }
    }

    public List<Reservation> getReservationsBySegments(List<UUID>segmentIds){
        return reservationRepository.findReservationBySegments(segmentIds);
    }

}
