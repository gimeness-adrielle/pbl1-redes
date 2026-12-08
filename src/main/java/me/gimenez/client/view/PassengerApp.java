package me.gimenez.client.view;

import me.gimenez.client.PassengerClient;
import me.gimenez.domain.dto.ItineraryDTO;
import me.gimenez.domain.dto.ReputationSummary;
import me.gimenez.domain.models.Reservation;
import me.gimenez.domain.models.Segment;
import me.gimenez.domain.dto.Response;
import me.gimenez.util.TimeUtil;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Scanner;

import static me.gimenez.util.InputValidation.*;
import static me.gimenez.util.Utility.CONFIRM_WINDOW;
import static me.gimenez.util.ViewFormat.dateTime;
import static me.gimenez.util.ViewFormat.money;

public class PassengerApp {

    private static final Scanner sc =  new Scanner(System.in);
    private static final String RULES_NOTICE =
            "[AVISO] Atenção às regras do sistema, veja no menu a opção 9 para ler as regras antes de usar o sistema.\n";

    private final PassengerClient passengerClient;

    public PassengerApp(PassengerClient passengerClient) {
        this.passengerClient = passengerClient;
    }

    public void start() {
        while(true) {
            System.out.println("\nBem vindo ao painel de passageiro!\n");

            System.out.println("Selecione uma opção:\n");
            System.out.println("1- Buscar itinerários");
            System.out.println("2- Minhas reservas");
            System.out.println("3- Cancelar reservas");
            System.out.println("4- Confirmar presença");
            System.out.println("5- Liberar pagamento e avaliar");
            System.out.println("6- Denunciar um motorista");
            System.out.println("7- Minha carteira");
            System.out.println("8- Minha reputação");
            System.out.println("9- Ler regras do sistema [LEIA ANTES DE USAR]");
            System.out.println("q- Sair");

            String choice = sc.nextLine();

            System.out.println();

            switch (choice) {
                case "1": showSearchItinerary(); break;
                case "2": showListReservations("ALL"); break;
                case "3": showDeleteReservation(); break;
                case "4": showConfirmPresence(); break;
                case "5": showReleasePaymentAndRate(); break;
                case "6": showReportDriver(); break;
                case "7": showWallet(); break;
                case "8": showReputation(); break;
                case "9": showRules(); break;
                case "Q":
                case "q": return;
                default:
                    System.out.println("Opção inválida. Digite uma opção válida ou 'q' para sair.");
            }
        }
    }

    private void showSearchItinerary(){
        System.out.println(RULES_NOTICE);

        System.out.println("Você está procurando itinerários.");
        System.out.println("Digite 'q' para sair a qualquer momento.\n");

        System.out.print("Insira a origem que deseja procurar: ");
        String origin = sc.nextLine();
        if (isQuitting(origin)){ return; }

        System.out.print("Insira o destino: ");
        String destination = sc.nextLine();
        if (isQuitting(destination)){ return; }

        LocalDate date = readLocalDate("Digite a data que deseja viajar (dd/MM/yyyy): ");

        List<ItineraryDTO.Response> itineraries = passengerClient.searchItinerary(normalize(origin), normalize(destination), date);

        if (itineraries.isEmpty()){
            System.out.println("Não foram encontrados itinerários.");
            return;
        }

        for (int i=0; i<itineraries.size(); i++) {
            ItineraryDTO.Response itineraryResponse = itineraries.get(i);
            printItinerary(itineraryResponse.segments(), itineraryResponse.totalPrice(), i, null, "ALL");
        }

        Integer idx = readInteger("Para reservar, digite o número do itinerário desejado, ou digite 'q' para cancelar.\n");
        if (idx == null){ return; }

        ItineraryDTO.Response itineraryResponse = itineraries.get(idx-1);
        if (itineraryResponse == null){
            System.out.println("Número do itinerário não encontrado.");
            return;
        }

        Response response = passengerClient.reserveItinerary(itineraryResponse.segments());

        System.out.println(response.message());
    }

    private List<Reservation.Summary> showListReservations(String filter){
        List<Reservation.Summary> reservations;
        try{
            reservations = passengerClient.listReservations(filter);
        } catch (RuntimeException e){
            System.out.println(e.getMessage());
            return null;
        }

        if (reservations.isEmpty()){
            System.out.println("Você não tem reservas.");
            return null;
        }

        System.out.println("\n=== Suas reservas ====\n");

        for (int i=0; i<reservations.size(); i++) {
            Reservation.Summary summary = reservations.get(i);
            Reservation reservation= summary.reservation();
            List<Segment.Status> segmentStatus = summary.segmentStatus();

            printItinerary(reservation.segments(), reservation.totalPrice(), i, segmentStatus, filter);
        }

        return reservations;
    }

    private void showDeleteReservation(){
        System.out.println("[AVISO] Atenção as regras do sistema, veja no menu a opção 9 para ler as regras antes de usar o sistema.\n");

        List<Reservation.Summary> reservations = showListReservations("ALL");
        if (reservations == null){ return; }

        Integer idx = readInteger("Digite o número do itinerário para deletar ou digite 'q' para cancelar.\n ");
        if (idx == null){ return; }

        Reservation reservation = reservations.get(idx-1).reservation();

        if (reservation == null){
            System.out.println("Reserva não encontrada.");
            return;
        }

        Response response = passengerClient.deleteReservation(reservation.id());

        System.out.println(response.message());
    }

    private void showConfirmPresence(){
        System.out.println("[AVISO] Atenção as regras do sistema, veja no menu a opção 9 para ler as regras antes de usar o sistema.\n");

        List<Reservation.Summary> reservations = showListReservations("PRESENCE_PENDING");
        if (reservations == null){ return; }

        Integer idx = readInteger("Digite o número do itinerário para confirmar sua presença ou digite 'q' para cancelar.\n ");
        if (idx == null){ return; }

        Reservation.Summary summary = reservations.get(idx-1);

        System.out.println("\n=== Trechos da reserva ===\n");
        printSegment(summary.reservation().segments(), summary.segmentStatus(), "ONGOING");

        Integer segmentIdx = readInteger("Digite o número do trecho para confirmar sua presença ou digite 'q' para cancelar.\n ");
        if (segmentIdx == null){ return; }

        Response response = passengerClient.confirmPresence(summary.reservation().id(), segmentIdx-1);
        System.out.println(response.message());
    }

    private void showReleasePaymentAndRate(){
        List<Reservation.Summary> reservations = showListReservations("PRESENCE_CONFIRMED");
        if (reservations == null){ return; }

        if (reservations.isEmpty()){
            System.out.println("É necessário ter presença confirmada no trecho para liberar o pagamento e avaliar o motorista.");
            System.out.println("Veja se não há presenças pendentes em seus trechos em andamento (Opção 4 do menu).");
            return;
        }

        Integer idx = readInteger("Digite o número do itinerário para liberar o pagamento ou digite 'q' para cancelar.\n ");
        if (idx == null){ return; }

        Reservation.Summary summary = reservations.get(idx-1);
        boolean hasPresenceConfirmed = summary.segmentStatus().stream()
                .anyMatch(status -> status == Segment.Status.PRESENCE_CONFIRMED);

        if (!hasPresenceConfirmed){
            System.out.println("Não há trechos com presença confirmada neste itinerário.");
            return;
        }

        printSegment(summary.reservation().segments(), summary.segmentStatus(), "PRESENCE_CONFIRMED");

        Integer segmentIdx = readInteger("Digite o número do trecho para liberar pagamento e avaliar ou digite 'q' para cancelar.\n ");
        if (segmentIdx == null){ return; }

        Response response1 = passengerClient.releasePayment(summary.reservation().id(), segmentIdx-1);
        System.out.println(response1.message());

        if(response1.status().equals("ERROR")){
            return;
        }

        System.out.println("Avalie o motorista deste trecho:");
        System.out.println("1- Péssimo");
        System.out.println("2- Ruim");
        System.out.println("3- Regular");
        System.out.println("4- Bom");
        System.out.println("5- Excelente");
        System.out.println("q- Não avaliar");
        Integer rating = readInteger("Digite a nota de 1 a 5 para avaliar o motorista ou digite 'q' para não avaliar.\n ");
        if (rating == null){ return; }

        Response response2 = passengerClient.rateDriver(summary.reservation().id(), segmentIdx-1, rating);
        System.out.println(response2.message());
    }

    private void showReportDriver(){
        List<Reservation.Summary> reservations = showListReservations("PRESENCE_CONFIRMED");
        if (reservations == null){ return; }

        if (reservations.isEmpty()){
            System.out.println("É necessário ter presença confirmada no trecho para denunciar o motorista.");
            System.out.println("Veja se não há presenças pendentes em seus trechos em andamento (Opção 4 do menu).");
            return;
        }

        Integer idx = readInteger("Digite o número do itinerário para denunciar o motorista ou digite 'q' para cancelar.\n ");
        if (idx == null){ return; }

        Reservation.Summary summary = reservations.get(idx-1);
        boolean hasPresenceConfirmed = summary.segmentStatus().stream()
                .anyMatch(status -> status == Segment.Status.PRESENCE_CONFIRMED);

        if (!hasPresenceConfirmed){
            System.out.println("Não há trechos com presença confirmada neste itinerário.");
            return;
        }

        List<Segment> completedSegments = summary.reservation().segments().stream()
                .filter(s -> !LocalDateTime.now().isAfter(s.getArrivalAt().plusSeconds(CONFIRM_WINDOW)))
                .toList();

        printSegment(completedSegments, summary.segmentStatus(), "PRESENCE_CONFIRMED");

        Integer segmentIdx = readInteger("Digite o número do trecho para denunciar o motorista ou digite 'q' para cancelar.\n ");
        if (segmentIdx == null){ return; }

        System.out.println("Digite o motivo da denúncia:");
        System.out.println("1- Comportamento");
        System.out.println("2- Segurança");
        System.out.println("3- Fraude");
        System.out.println("4- Outro");
        Integer category = readInteger("Digite o número do motivo da denúncia ou digite 'q' para cancelar.\n ");
        if (category == null){ return; }

        System.out.println("Deseja adicionar uma descrição à denúncia? (opcional)");
        System.out.println("1- Sim");
        System.out.println("2- Não");
        Integer choice = readInteger("Digite o número da opção ou digite 'q' para cancelar.\n ");
        if (choice == null){ return; }

        if (choice == 1){ System.out.println("Digite a descrição da denúncia:"); }
        String description = choice == 1 ? sc.nextLine() : null;
        if (choice != 1 && choice != 2){
            System.out.println("Opção inválida. Enviando sem descrição...");
        }

        Response response = passengerClient.reportDriver(summary.reservation().id(), segmentIdx-1, category, description);
        System.out.println(response.message());
    }

    private void showWallet(){
        BigInteger balance = passengerClient.getBalance();
        if (balance == null){
            System.out.println("Não foi possível consultar seu saldo.");
            return;
        }
        System.out.printf("Saldo:" + money(balance) + "\n");
    }

    private void showReputation(){
        ReputationSummary summary = passengerClient.getReputation();

        if (summary == null){
            System.out.println("Não foi possível consultar sua reputação.");
            return;
        }

        System.out.println("Minha reputação: " + summary.averageGrade() + " ⭐ Avaliações");
        System.out.println("--------------------------------");
        System.out.println("OCORRÊNCIAS:");
        System.out.println("Cancelamentos tardios: " + summary.lateCancellations());
        System.out.println("Viagens sem presença confirmada: " + summary.unconfirmedTrips());
        System.out.println("Denúncias recebidas: " + summary.reportsReceived());
        System.out.println("--------------------------------");
    }

    private void showRules(){
        System.out.println("===== Regras do sistema =====\n");

        System.out.println("1. Cancelamento de reservas:");
        System.out.println("   - Cancelamento com mais de 24h de antecedência da viagem: reembolso total do valor pago;");
        System.out.println("   - Cancelamento com menos de 24h de antecedência da viagem: reembolso parcial do valor pago (70%);");
        System.out.println("   - Cancelamento após o início da viagem: não há reembolso do valor pago.");
        System.out.println("   - Cancelamento tardio resulta em penalidade, afetando negativamente a reputação do passageiro.\n");

        System.out.println("2. Presença em viagens:");
        System.out.println("   - Confirmar presença é obrigatório para viagens em andamento;");
        System.out.println("   - Não confirmar presença pode resultar em penalidade, afetando negativamente a reputação do passageiro;");
        System.out.println("   - Não é possível confirmar presença antes do início da viagem e nem após o término da viagem + 1 hora de tolerância.\n");
    }

    private void printItinerary(List<Segment> segments, double totalPrice, int i, List<Segment.Status> segmentStatus, String filter){
        System.out.println("\nItinerário " + (i+1) + " | Preço total: R$" + totalPrice);
        System.out.println("Trechos: ");

        printSegment(segments, segmentStatus, filter);

        System.out.println("\n");
    }

    private void printSegment(List<Segment> segments, List<Segment.Status> segmentStatus, String filter){
        for (int i=0; i<segments.size(); i++) {
            Segment s = segments.get(i);

            System.out.print("    " + (i+1) + "- " + s.getOrigin() + " → " + s.getDestination() + " (R$ " + s.getPrice() + ")");
            System.out.println(" | Tempo de viagem: " + s.getDepartureAt() + " ~ " + s.getArrivalAt());
//            System.out.println("               Avaliação do Motorista: ");

            if (segmentStatus != null){
                Segment.Status status = segmentStatus.get(i);
                switch (status){
                    case HELD:
                        System.out.println("               Confirme a presença até: " + dateTime(s.getArrivalAt().plusHours(CONFIRM_WINDOW)));
                        break;
                    case PAYMENT_CONFIRMED:
                        System.out.println("               Status: Pagamento confirmado.");
                        break;
                    case PAID_WITHOUT_CONFIRMATION:
                        System.out.println("               Status: Pagamento realizado, mas presença não confirmada.");
                        break;
                    case REFUNDED:
                        System.out.println("               Status: Pagamento reembolsado.");
                        break;
                    case PRESENCE_CONFIRMED:
                        System.out.println("               Status: Presença confirmada.");
                        break;
                }
            }
        }
    }

}
