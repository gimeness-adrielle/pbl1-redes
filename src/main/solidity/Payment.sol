// SPDX-License-Identifier: MIT
pragma solidity ^0.8.20;

import "../../../blockchain/lib/openzeppelin/contracts/token/ERC20/IERC20.sol";
import "./Reputation.sol";

contract Payment {

    enum ReservationStatus {
        Nonexistent,    // The reservations does not exist yet.
        Pending,        // Step 1 of 2PC: funds held, but the reservation has not yet been commited.
        Confirmed,      // Step 2 of 2PC: the reservation is commited and valid.
        Aborted         // Step 2 of 2PC: the reservation is aborted and invalid.
    }

    enum SegmentStatus {
        Held,               // The segment payment is held and waiting for the trip to start.
        PaymentConfirmed,   // The segment payment has been released and the passenger confirmed presence.
        PaidWithoutConfirmation, // The segment payment has been released but the passenger did not confirm presence.
        Refunded,           // The segment payment has been refunded to the passenger.
        PresenceConfirmed   // The passenger confirmed presence, but the payment has not yet been released.
    }

    /// Represents the data for a segment input when creating a reservation.
    struct SegmentInput {
        address driver;   // Driver who will receive the payment for this segment.
        uint256 value;      // Segment value in cents.
        uint64 departure;   // Timestamp Unix of the segment departure.
        uint64 arrival;     // Timestamp Unix of the segment arrival.
    }

    // Structure that will be stored on the blockchain for each segment.
    struct Segment {
        address driver;       // Driver who will receive the payment for this segment.
        SegmentStatus status;   // Current payment status of the segment.
        uint256 value;          // Segment value in cents.
        uint64 departure;       // Timestamp Unix of the segment departure.
        uint64 arrival;         // Timestamp Unix of the segment arrival.
    }

    // Structure that will be stored on the blockchain for each reservation.
    struct Reservation {
        address passenger;          // Passenger who made the reservation.
        ReservationStatus status;   // Current status of the reservation (2PC).
        uint64 createdAt;           // Timestamp Unix of when the reservation was created.
        Segment[] segments;         // List of segments associated with the reservation.
    }

    IERC20 public immutable token;             // VaiJuntoToken ERC20 contract address.
    Reputation public immutable reputation;    // Reputation contract address.

    /**
     * Defines the minimum advance notice required to cancel a segment without any penalty.
     * The comparison is based on the departure time of each segment.
     */
    uint64 public immutable cancelWindow;

    /**
     * Sets the additional time allowed after arrival for the passenger to confirm their presence.
     * The comparison is based on the arrival time of each segment.
     * After this period, anyone will be able to authorize the release of the payment.
     */
    uint64 public immutable confirmWindow;

    /**
     * Defines the percentage of the segment value that will be retained by the driver in case of a late cancellation.
     * The percentage is expressed as an integer between 0 and 100.
     */
    uint256 public immutable retentionPercentage;

    // ---------- Storage ----------
    /** reservationId => Reservation | Stores all reservations by their unique identifier. */
    mapping(bytes32 => Reservation) private reservations;

    /** reservationId => segmentIndex => bool | Indicates whether a segment has been evaluated by the passenger. */
    mapping(bytes32 => mapping(uint256 => bool)) public wasEvaluated;

    /** reservationId => segmentIndex => userAddress => bool | Indicates whether a user has reported a segment. */
    mapping(bytes32 => mapping(uint256 => mapping(address => bool))) public wasReported;

    // ---------- Events/Logs ----------
    event ReservationCreated(bytes32 indexed reservationId, address indexed passanger, uint256 total);
    event ReservationConfirmed(bytes32 indexed reservationId);
    event ReservationAborted(bytes32 indexed reservationId, uint256 refundedTotal);
    event PresenceConfirmed(bytes32 indexed reservationId, uint256 indexed segmentIdx);
    event RefundedSegment(bytes32 indexed reservationId, uint256 indexed segmentIdx,
        uint256 refundedTotal, uint256 retainedTotal);
    event PaidSegment(bytes32 indexed reservationId, uint256 indexed segmentIdx,
        address indexed driver, uint256 value, bool presenceConfirmed);

    constructor(    // Dependencies injected at deployment time.
        address _token,             // VaiJuntoToken ERC20 contract address.
        address _reputation,         // Reputation contract address.
        uint64 _cancelWindow, // Minimum advance notice for cancellation without penalty.
        uint64 _confirmWindow,  // Additional time after arrival for passenger to confirm presence.
        uint256 _retentionPercentage        // Percentage of the segment value retained by the driver in case of late cancellation.
    ){
        require(_token != address(0) && _reputation != address(0), "Endereco de contrato invalido");
        require(_retentionPercentage <= 100, "Percentual de retencao invalido");
        token = IERC20(_token);
        reputation = Reputation(_reputation);
        cancelWindow = _cancelWindow;
        confirmWindow = _confirmWindow;
        retentionPercentage = _retentionPercentage;
    }

    // ---------- Reservations ----------

    /// Step 1: Puts a hold on the funds. The reservations remains PENDING until the 2PC is completed.
    function createReservation(bytes32 reservationId, SegmentInput[] calldata input) external {
        // Prevents duplication: ensures that no one can use the same ID to overwrite an existing reservation.
        require(reservations[reservationId].status == ReservationStatus.Nonexistent, "Esta reserva ja existe");

        Reservation storage r = reservations[reservationId];    // Finds an existing reservation or creates one if it does not exist
        uint256 total = 0;      // Calculates the total value of the reservation by summing the values of all segments.
        for (uint256 i = 0; i < input.length; i++) {
            SegmentInput calldata e = input[i];
            require(e.driver != address(0) && e.driver != msg.sender, "Motorista destinatario invalido");
            require(e.value > 0, "Valor de trecho invalido");
            require(e.departure > block.timestamp, "O horario de partida nao pode estar no passado");
            require(e.arrival >= e.departure, "O horario de chegada nao pode ser anterior ao de partida");
            total += e.value;

            // Creates a new segment and adds it to the reservation.
            Segment storage s = r.segments.push();
            s.driver = e.driver;
            s.departure = e.departure;
            s.arrival = e.arrival;
            s.value = e.value;
        }
        r.passenger = msg.sender;
        r.status = ReservationStatus.Pending;
        r.createdAt = uint64(block.timestamp);

        require(token.transferFrom(msg.sender, address(this), total), "Falha ao travar saldo");
        emit ReservationCreated(reservationId, msg.sender, total);
    }

    /// 2PC worked: finalizes the reservation. It can only be executed when the reservation is PENDING.
    function confirmReservation(bytes32 reservationId) external {
        // Checks that the reservation is PENDING.
        Reservation storage r = _reservation(reservationId, ReservationStatus.Pending);

        // Checks if the sender is the passenger who created the reservation to prevent unauthorized confirmations.
        require(msg.sender == r.passenger, "Apenas o passageiro autorizado pode confirmar a reserva");

        r.status = ReservationStatus.Confirmed;
        emit ReservationConfirmed(reservationId);
    }

    /// 2PC was aborted: 100% is returned, with no amount withheld. This applies only while the status is PENDING.
    function undoPaymentLock(bytes32 reservationId) external {
        Reservation storage r = _reservation(reservationId, ReservationStatus.Pending);
        require(msg.sender == r.passenger, "Apenas o passageiro autorizado pode desfazer a reserva");
        r.status = ReservationStatus.Aborted;

        uint256 total = 0;
        for (uint256 i = 0; i < r.segments.length; i++) {
            r.segments[i].status = SegmentStatus.Refunded;
            total += r.segments[i].value;
        }
        require(token.transfer(r.passenger, total), "Falha ao devolver o dinheiro.");
        emit ReservationAborted(reservationId, total);
    }

    // ---------- Cancellation (always before the DEPARTURE of each segment) ----------
    // Implements the financial rules for when someone cancels a trip.

    /// The passenger cancels. Each segment that has not yet departed is subject to the time-limit rule.
    function cancelReservation(bytes32 reservationId) external {
        Reservation storage r = _reservation(reservationId, ReservationStatus.Confirmed);
        require(msg.sender == r.passenger, "Apenas o passageiro autorizado pode desfazer a reserva");

        bool hasSegmentsToCancel = false;     // Indicates if at least one segment was canceled and refunded.
        bool itsLate = false;
        for (uint256 i = 0; i < r.segments.length; i++) {
            Segment storage s = r.segments[i];
            if (s.status != SegmentStatus.Held) continue;     // Already paid or refunded: no returns
            if (block.timestamp >= s.departure) continue;       // Already shipped: no returns

            hasSegmentsToCancel = true;
            uint256 retained = 0;

            // If there is less time remaining until departure than the cancellation window allows,
            // the cancellation will be considered late.
            if (s.departure - block.timestamp < cancelWindow) {
                retained = (s.value * retentionPercentage) / 100;
                itsLate = true;
            }

            s.status = SegmentStatus.Refunded;
            require(token.transfer(r.passenger, s.value - retained), "Falha ao devolver dinheiro.");
            if (retained > 0) {
                require(token.transfer(s.driver, retained), "Falha ao reter dinheiro.");
            }
            emit RefundedSegment(reservationId, i, s.value - retained, retained);
        }
        require(hasSegmentsToCancel, "Nenhum trecho a cancelar");

        // If a cancellation occurs late, records an incident affecting the passenger's reputation.
        if (itsLate) {
            reputation.register(
                msg.sender, Reputation.Type.LATE_CANCELLATION, msg.sender,
                0, reservationId, ""
            );
        }
    }

    /// The driver cancels their segment. The itinerary ceases to exist: the passenger receives a 100% refund.
    /// for all segments that have not yet departed, including those operated by other drivers.
    function cancelRide(bytes32 reservationId, uint256 segmentIdx) external {
        Reservation storage r = _reservation(reservationId, ReservationStatus.Confirmed);
        Segment storage targetSegment = r.segments[segmentIdx];
        require(msg.sender == targetSegment.driver, "Apenas o motorista do trecho pode cancelar");
        require(targetSegment.status == SegmentStatus.Held, "Trecho nao esta travado");
        require(block.timestamp < targetSegment.departure, "A viagem ja comecou");

        bool itsLate = (targetSegment.departure - block.timestamp) < cancelWindow;

        for (uint256 i = 0; i < r.segments.length; i++) {
            Segment storage s = r.segments[i];
            if (s.status != SegmentStatus.Held) continue;
            if (block.timestamp >= s.departure) continue;

            s.status = SegmentStatus.Refunded;
            require(token.transfer(r.passenger, s.value), "Falha ao devolver dinheiro.");
            emit RefundedSegment(reservationId, i, s.value, 0);
        }

        if (itsLate) {
            reputation.register(
                msg.sender, Reputation.Type.LATE_CANCELLATION, msg.sender,
                0, reservationId, ""
            );
        }
    }

    // ---------- Trip: passenger presence and payment ----------

    /// This feature allows the passenger to declare that they have boarded for a specific segment of their itinerary.
    /// It is valid from the time of departure until the end of the designated period (arrival time + confirmation window).
    function confirmPresence(bytes32 reservationId, uint256 segmentIdx) external {
        Reservation storage r = _reservation(reservationId, ReservationStatus.Confirmed);
        require(msg.sender == r.passenger, "Apenas o passageiro autorizado pode confirmar presenca");
        Segment storage s = r.segments[segmentIdx];
        require(s.status == SegmentStatus.Held, "Trecho nao esta travado");
        require(block.timestamp >= s.departure, "A viagem ainda nao comecou. Confirme a presenca apos a partida.");
        require(block.timestamp <= s.arrival + confirmWindow, "Prazo para confirmar presenca encerrado");

        s.status = SegmentStatus.PresenceConfirmed;
        emit PresenceConfirmed(reservationId, segmentIdx);
    }

    /// Releases the payment once the passenger has confirmed their presence and the trip has arrived at the scheduled time.
    function releasePayment(bytes32 reservationId, uint256 segmentIdx) external {
        Reservation storage r = _reservation(reservationId, ReservationStatus.Confirmed);
        require(msg.sender == r.passenger, "Apenas o passageiro autorizado pode liberar pagamento");
        Segment storage s = r.segments[segmentIdx];
        require(s.status == SegmentStatus.PresenceConfirmed, "Confirme a presenca primeiro");
        require(block.timestamp >= s.arrival, "A viagem ainda nao terminou");

        _pay(reservationId, segmentIdx, s, true);
    }

    /// Once the arrival + confirmation window is reached, anyone can release the payment.
    /// If the passenger has never confirmed their attendance, they are assigned the label NOT_CONFIRMED.
    function releasePaymentByDeadline(bytes32 reservationId, uint256 segmentIdx) external {
        Reservation storage r = _reservation(reservationId, ReservationStatus.Confirmed);
        Segment storage s = r.segments[segmentIdx];
        require(s.status == SegmentStatus.Held || s.status == SegmentStatus.PresenceConfirmed,
            "O pagamento do trecho nao pode ser liberado");
        require(block.timestamp > s.arrival + confirmWindow, "Prazo de confirmacao ainda esta aberto");

        bool hasConfirmed = (s.status == SegmentStatus.PresenceConfirmed);
        _pay(reservationId, segmentIdx, s, hasConfirmed);

        if (!hasConfirmed) {
            reputation.register(r.passenger, Reputation.Type.NOT_CONFIRMED, msg.sender, 0, reservationId, "");
        }
    }

    // ---------- Reputation ----------

    /// Only those who confirmed their presence and had their segment paid for can provide an rating.
    function rate(bytes32 reservationId, uint256 segmentIdx, uint8 nota) external {
        Reservation storage r = _reservation(reservationId, ReservationStatus.Confirmed);
        require(msg.sender == r.passenger, "Apenas o passageiro que viajou pode avaliar o motorista.");
        Segment storage s = r.segments[segmentIdx];
        require(s.status == SegmentStatus.PaymentConfirmed, "Apenas apos confirmar presenca e pagar.");
        require(!wasEvaluated[reservationId][segmentIdx], "Este trecho ja foi avaliado.");

        wasEvaluated[reservationId][segmentIdx] = true;
        reputation.register(s.driver, Reputation.Type.RATING, msg.sender, nota, reservationId, "");
    }

    /// For any given trip segment, both the passenger and the driver can report each other—once—after the trip has taken place.
    function report(bytes32 reservationId, uint256 segmentIdx, uint8 category, string calldata description) external {
        Reservation storage r = _reservation(reservationId, ReservationStatus.Confirmed);
        address driver = r.segments[segmentIdx].driver;

        require(msg.sender == r.passenger || msg.sender == driver, "Apenas participantes do trecho podem denunciar.");
        require(block.timestamp >= r.segments[segmentIdx].departure, "A viagem ainda nao comecou.");
        require(r.segments[segmentIdx].status != SegmentStatus.Refunded, "O trecho foi cancelado.");
        require(!wasReported[reservationId][segmentIdx][msg.sender], "Este motorista ja foi denunciado.");

        wasReported[reservationId][segmentIdx][msg.sender] = true;
        address reported = (msg.sender == r.passenger) ? driver : r.passenger;
        reputation.register(reported, Reputation.Type.REPORT, msg.sender, category, reservationId, description);
    }

    // ---------- Read-only (audit) ----------

    function reservation(bytes32 reservationId) external view
    returns (address passenger, uint8 status, uint64 createdAt, uint256 quantity)
    {
        Reservation storage r = reservations[reservationId];
        return (r.passenger, uint8(r.status), r.createdAt, r.segments.length);
    }

    function segment(bytes32 reservationId, uint256 segmentIdx) external view
    returns (address driver, uint256 value, uint64 departure, uint64 arrival, uint8 status)
    {
        Segment storage s = reservations[reservationId].segments[segmentIdx];
        return (s.driver, s.value, s.departure, s.arrival, uint8(s.status));
    }

    // ---------- auxiliaries ----------

    function _pay(bytes32 reservationId, uint256 segmentIdx, Segment storage s, bool hasConfirmedPresence) private {
        s.status = hasConfirmedPresence ? SegmentStatus.PaymentConfirmed : SegmentStatus.PaidWithoutConfirmation;
        require(token.transfer(s.driver, s.value), "Falha ao pagar motorista.");
        emit PaidSegment(reservationId, segmentIdx, s.driver, s.value, hasConfirmedPresence);
    }

    /// Retrieves a reservation by its ID and checks that it is in the expected status.
    function _reservation(bytes32 reservationId, ReservationStatus expectedStatus) private view returns (Reservation storage r) {
        r = reservations[reservationId];
        require(r.status == expectedStatus, "Estado invalido da reserva");
    }
}