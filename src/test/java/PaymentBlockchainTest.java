import me.gimenez.server.blockchain.contracts.Payment;
import me.gimenez.server.blockchain.contracts.Reputation;
import me.gimenez.server.blockchain.contracts.VaiJuntoToken;
import org.junit.jupiter.api.*;
import org.web3j.crypto.Credentials;
import org.web3j.crypto.Keys;
import org.web3j.protocol.Web3j;
import org.web3j.protocol.http.HttpService;
import org.web3j.tx.RawTransactionManager;
import org.web3j.tx.TransactionManager;
import org.web3j.tx.gas.ContractGasProvider;
import org.web3j.tx.gas.StaticGasProvider;
import org.web3j.tx.response.PollingTransactionReceiptProcessor;

import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class PaymentBlockchainTest {
    static final String NODE = "http://host.docker.internal:8545";
    static final long CHAIN_ID = 2026;
    static final ContractGasProvider GAS = new StaticGasProvider(BigInteger.ZERO, BigInteger.valueOf(4_000_000));
    static final int REPORT = 3;

    static final long CANCEL_WINDOW = 60, CONFIRM_WINDOW = 30, RETENTION = 30;
    static final int RATING = 0, LATE_CANCELLATION = 1, UNCONFIRMED = 2;
    static final long DURATION = 30;

    static Web3j web3j;
    static Credentials company;
    static VaiJuntoToken token;
    static Reputation reputation;
    static Payment payment;

    record Scene(Credentials passenger, Credentials driver1, Credentials driver2, byte[] reservationId) {}

    @BeforeAll
    static void setup() throws Exception {
        web3j = Web3j.build(new HttpService(NODE));
        boolean up;
        try { web3j.ethBlockNumber().send(); up = true; } catch (Exception e) { up = false; }
        Assumptions.assumeTrue(up, "Nó Besu inacessível em " + NODE);

        company = Credentials.create(Keys.createEcKeyPair());

        token = VaiJuntoToken.deploy(web3j, tm(company), GAS, List.of(company.getAddress())).send();
        reputation = Reputation.deploy(web3j, tm(company), GAS).send();
        payment = Payment.deploy(web3j, tm(company), GAS,
                token.getContractAddress(), reputation.getContractAddress(),
                BigInteger.valueOf(CANCEL_WINDOW), BigInteger.valueOf(CONFIRM_WINDOW),
                BigInteger.valueOf(RETENTION)).send();
        reputation.configPayment(payment.getContractAddress()).send();
    }

    // Auxiliary Methods

    static TransactionManager tm(Credentials c) {
        return new RawTransactionManager(web3j, c, CHAIN_ID,
                new PollingTransactionReceiptProcessor(web3j, 1000, 60));
    }

    static VaiJuntoToken tokenAs(Credentials c) {
        return VaiJuntoToken.load(token.getContractAddress(), web3j, tm(c), GAS);
    }

    static Payment paymentAs(Credentials c) {
        return Payment.load(payment.getContractAddress(), web3j, tm(c), GAS);
    }

    static byte[] bytes32(UUID uuid) {
        return ByteBuffer.allocate(32).putLong(uuid.getMostSignificantBits())
                .putLong(uuid.getLeastSignificantBits()).array();
    }

    static void sleepUntil(long epoch) throws InterruptedException {
        while (Instant.now().getEpochSecond() < epoch) Thread.sleep(500);
    }

    static long balance(Credentials c) throws Exception {
        return token.balanceOf(c.getAddress()).send().longValueExact();
    }

    static long counter(Credentials u, int type) throws Exception {
        return reputation.counter(u.getAddress(), BigInteger.valueOf(type)).send().longValueExact();
    }

    static int status(byte[] id) throws Exception {
        return payment.reservation(id).send().component2().intValue();
    }

    static long departure(byte[] id) throws Exception {
        return payment.segment(id, BigInteger.ZERO).send().component3().longValue();
    }

    static long arrival(byte[] id) throws Exception {
        return payment.segment(id, BigInteger.ZERO).send().component4().longValue();
    }

    /** Creates a scenario with a passenger with 100.000 balance, reserving two segments (one per driver), both departing in 'seconds'. */
    static Scene create(long seconds, long v1, long v2, boolean confirmed) throws Exception {
        Credentials passenger = Credentials.create(Keys.createEcKeyPair());
        Credentials driver1 = Credentials.create(Keys.createEcKeyPair());
        Credentials driver2 = Credentials.create(Keys.createEcKeyPair());

        token.emitir(passenger.getAddress(), BigInteger.valueOf(100_000)).send();

        byte[] reservationId = bytes32(UUID.randomUUID());
        BigInteger departure = BigInteger.valueOf(Instant.now().getEpochSecond() + seconds);
        BigInteger arrival = departure.add(BigInteger.valueOf(DURATION));

        tokenAs(passenger).approve(payment.getContractAddress(), BigInteger.valueOf(v1 + v2)).send();

        paymentAs(passenger).createReservation(reservationId, List.of(
                new Payment.SegmentInput(driver1.getAddress(), BigInteger.valueOf(v1), departure, arrival),
                new Payment.SegmentInput(driver2.getAddress(), BigInteger.valueOf(v2), departure, arrival)))
                .send();

        // Confirms the reservation if requested, otherwise it remains pending (2PC).
        if (confirmed) paymentAs(passenger).confirmReservation(reservationId).send();

        return new Scene(passenger, driver1, driver2, reservationId);
    }

    // Tests

    /**
     * This test checks that when a payment is reversed (due to a reservation aborted by 2PC)
     * the passenger's balance is fully refunded and the reservation status is updated to "Aborted".
     * It also verifies that attempting to undo the payment lock again or confirm the reservation
     * after it has been undone cannot be done, and will throw an exception.
     */
    @Test
    void shouldRefundAllMoney_whenPaymentIsReversed() throws Exception {
        // creates a reservation with 2 segments, total cost 8.000, departure in 1h.
        Scene c = create(3600, 2_000, 6_000, false);
        assertEquals(92_000, balance(c.passenger()));          // locked 8.000
        assertEquals(1, status(c.reservationId()));             // Pending status

        paymentAs(c.passenger()).undoPaymentLock(c.reservationId()).send();    // undo the payment lock
        assertEquals(100_000, balance(c.passenger()));      // all refunded
        assertEquals(3, status(c.reservationId()));             // Aborted status

        assertThrows(Exception.class, () -> paymentAs(c.passenger()).undoPaymentLock(c.reservationId()).send());    // can't undo twice
        assertThrows(Exception.class, () -> paymentAs(c.passenger()).confirmReservation(c.reservationId()).send());     // can't confirm after undo
    }

    /**
     * Tests that when a cancellation is made in advance (before the cancellation window),
     * the passenger receives a full refund and no late cancellation counter is incremented.
     */
    @Test
    void shouldRefundAllMoney_whenCancellationIsMadeInAdvance() throws Exception {
        Scene c = create(3600, 4_000, 6_000, true);    // departure before the cancellation window
        paymentAs(c.passenger()).cancelReservation(c.reservationId()).send();

        assertEquals(100_000, balance(c.passenger()));
        assertEquals(0, balance(c.driver1()));
        assertEquals(0, counter(c.passenger(), LATE_CANCELLATION));  // No late cancellation counter incremented
    }

    /**
     * Tests that when a cancellation is made late (within the cancellation window),
     * the passenger receives a partial refund (70% of the total cost) and the drivers
     * receive 30% of their respective segment costs. Additionally, the late cancellation counter
     * for the passenger is incremented by 1 (reputation).
     */
    @Test
    void shouldRetainMoney_whenCancellationIsLate() throws Exception {
        // Total cost 10.000
        Scene c = create(50, 4_000, 6_000, true);      // departure within the cancellation window
        paymentAs(c.passenger).cancelReservation(c.reservationId()).send();

        assertEquals(97_000, balance(c.passenger()));          // receives 70% of 10.000
        assertEquals(1_200, balance(c.driver1()));          // 30% de 4.000
        assertEquals(1_800, balance(c.driver2()));          // 30% de 6.000
        assertEquals(1, counter(c.passenger(), LATE_CANCELLATION));
    }

    @Test
    void shouldImpactReputation_whenPresenceIsNotConfirmed() throws Exception {
        Scene c = create(15, 2_000, 6_000, true);
        long departure = departure(c.reservationId), arrival = arrival(c.reservationId);

        sleepUntil(departure + 1);
        paymentAs(c.passenger()).confirmPresence(c.reservationId(), BigInteger.ONE).send();     // confirms presence for segment 1

        sleepUntil(arrival + 2);
        assertThrows(Exception.class, () ->       // driver tries to release payment for segment 0, but presence time window hasn't passed yet.
                paymentAs(c.driver1()).releasePaymentByDeadline(c.reservationId(), BigInteger.ZERO).send());

        sleepUntil(arrival + CONFIRM_WINDOW + 3);  // waits for the presence confirmation window to pass

        // Anyone can release payment after the presence confirmation window has passed
        paymentAs(c.driver1()).releasePaymentByDeadline(c.reservationId(), BigInteger.ZERO).send();
        paymentAs(c.driver1()).releasePaymentByDeadline(c.reservationId(), BigInteger.ONE).send();

        assertEquals(2_000, balance(c.driver1()));
        assertEquals(6_000, balance(c.driver2()));
        assertEquals(1, counter(c.passenger(), UNCONFIRMED));      // only counts one unconfirmed presence, even though there were two segments.
        assertThrows(Exception.class, () ->                    // segment 0 already paid, can't confirm presence anymore.
                paymentAs(c.passenger()).confirmPresence(c.reservationId(), BigInteger.ZERO).send());
    }

    @Test
    void shouldImpactReputationAndFullRefund_whenDriverCancelsTooLate() throws Exception {
        Scene c = create(60, 4_000, 6_000, true);

        assertThrows(Exception.class, () ->        // driver2 tries to cancel one segment that is not his.
                paymentAs(c.driver2()).cancelRide(c.reservationId(), BigInteger.ZERO).send());

        paymentAs(c.driver1()).cancelRide(c.reservationId(), BigInteger.ZERO).send();
        assertEquals(100_000, balance(c.passenger()));  // all refunded
        assertEquals(0, balance(c.driver1()));
        assertEquals(0, balance(c.driver2()));
        assertEquals(1, counter(c.driver1(), LATE_CANCELLATION));
        assertEquals(0, counter(c.driver2(), LATE_CANCELLATION));
    }

    @Test
    void noOneTouchesSomeoneElseReservation() throws Exception {
        // Drivers cannot touch reservations that are not theirs.
        Scene pend = create(3600, 2_000, 6_000, false);
        assertThrows(Exception.class, () -> paymentAs(pend.driver1()).confirmReservation(pend.reservationId()).send());
        assertThrows(Exception.class, () -> paymentAs(pend.driver1()).undoPaymentLock(pend.reservationId()).send());

        Scene conf = create(3600, 2_000, 6_000, true);
        assertThrows(Exception.class, () -> paymentAs(conf.driver1()).cancelReservation(conf.reservationId()).send());

        // Passenger cannot confirm presence or rate before the trip starts.
        assertThrows(Exception.class, () ->
                paymentAs(conf.passenger()).confirmPresence(conf.reservationId(), BigInteger.ZERO).send());
        assertThrows(Exception.class, () ->
                paymentAs(conf.passenger()).rate(conf.reservationId(), BigInteger.ZERO, BigInteger.valueOf(5)).send());

        // Driver cannot release payment before deadline (arrival time + confirm window).
        assertThrows(Exception.class, () ->
                paymentAs(conf.driver1()).releasePaymentByDeadline(conf.reservationId(), BigInteger.ZERO).send());
    }

    @Test
    void shouldNotCreateReservation_whenThereIsNoBalance() throws Exception {
        Credentials passenger = Credentials.create(Keys.createEcKeyPair());
        Credentials driver = Credentials.create(Keys.createEcKeyPair());

        BigInteger departure = BigInteger.valueOf(Instant.now().getEpochSecond() + 3600);
        BigInteger arrival = departure.add(BigInteger.valueOf(DURATION));
        byte[] reservationId = bytes32(UUID.randomUUID());

        tokenAs(passenger).approve(payment.getContractAddress(), BigInteger.valueOf(5_000)).send();
        assertThrows(Exception.class, () -> paymentAs(passenger).createReservation(reservationId,
                List.of(new Payment.SegmentInput(driver.getAddress(), BigInteger.valueOf(5_000), departure, arrival)))
                .send());
        assertEquals(0, status(reservationId));
    }

    @Test
    void passengersAndDriversCanReportEachOther() throws Exception {
        // Can only report after the trip begins, once per segment.
        Scene c = create(15, 2_000, 6_000, true);
        sleepUntil(departure(c.reservationId()) + 2);

        // passenger reports driver1 for segment 0
        paymentAs(c.passenger()).report(c.reservationId(), BigInteger.ZERO, BigInteger.valueOf(2), "direcao perigosa").send();
        assertEquals(1, counter(c.driver1(), REPORT));

        // the record is public and has author and description
        var reg = reputation.record(c.driver1().getAddress(), BigInteger.ZERO).send();
        assertEquals(c.passenger().getAddress().toLowerCase(), reg.component2().toLowerCase());
        assertEquals("direcao perigosa", reg.component6());

        // driver reports passenger for segment 0
        paymentAs(c.driver1()).report(c.reservationId(), BigInteger.ZERO, BigInteger.ONE, "comportamento").send();
        assertEquals(1, counter(c.passenger(), REPORT));

        // cannot report twice for the same segment
        assertThrows(Exception.class, () -> paymentAs(c.passenger())
                .report(c.reservationId(), BigInteger.ZERO, BigInteger.ONE, "de novo").send());
        // driver cannot report for a segment that is not his
        assertThrows(Exception.class, () -> paymentAs(c.driver2())
                .report(c.reservationId(), BigInteger.ZERO, BigInteger.ONE, "intruso").send());
        // invalid category of report.
        assertThrows(Exception.class, () -> paymentAs(c.passenger())
                .report(c.reservationId(), BigInteger.ONE, BigInteger.valueOf(9), "x").send());
    }
}