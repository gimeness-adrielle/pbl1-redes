package me.gimenez.client.view;

import lombok.RequiredArgsConstructor;
import me.gimenez.client.DriverClient;
import me.gimenez.domain.dto.*;
import me.gimenez.domain.models.Segment;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;

import static me.gimenez.domain.models.Segment.Status.*;
import static me.gimenez.util.InputValidation.*;
import static me.gimenez.util.ViewFormat.dateTime;

@RequiredArgsConstructor
public class DriverApp {

    private static final Scanner sc =  new Scanner(System.in);
    private final DriverClient driverClient;

    public void start(){
        while(true){
            System.out.println("\nBem-vindo ao painel de motorista.\n");

            System.out.println("Selecione uma opção:\n");
            System.out.println("1- Cadastrar carona");
            System.out.println("2- Listar caronas cadastradas");
            System.out.println("3- Cancelar uma carona");
            System.out.println("4- Consultar saldo");
            System.out.println("5- Ver reservas nos meus trechos");
            System.out.println("6- Receber pagamentos pendentes");
            System.out.println("7- Denunciar um passageiro");
            System.out.println("8- Minha reputação");
            System.out.println("q- Sair");

            String choice = sc.nextLine();

            switch (choice) {
                case "1": showPublishRide(); break;
                case "2": showDriverRides(); break;
                case "3": showDeleteRide(); break;
                case "4": showBalance(); break;
                case "5": showDriverReservations(); break;
                case "6": showReleasePendingPayments(); break;
                case "7": showReportPassenger(); break;
                case "8": showReputation(); break;
                case "Q":
                case "q": return;
                default:
                    System.out.println("Opção inválida. Digite uma opção válida ou 'q' para sair.");
            }
        }
    }

    public void showPublishRide() {
        System.out.println("Você está cadastrando uma carona");
        System.out.println("Digite 'q' para sair a qualquer momento.\n");

        List<String> routes = new ArrayList<>();
        List<SegmentDTO.Request> segments = new ArrayList<>();

        Integer numOfCities = readInteger("Número de cidades em que você irá passar: ");
        if (numOfCities == null) { return; }

        Integer seats = readInteger("Quantidade de assentos: ");
        if (seats == null) { return; }

        for (int i = 0; i < numOfCities; i++) {
            System.out.println("Informe o nome da cidade " + (i+1) + ":");
            String city = sc.nextLine();
            if (isQuitting(city)){ return; }

            routes.add(normalize(city));
        }

        for (int i = 0; i < routes.size() - 1; i++) {
            String origin = routes.get(i);
            String destination = routes.get(i+1);

            System.out.println("Informe os detalhes do trecho:");
            System.out.println("Trecho " + (i+1) + ":\n     " + origin + " → " + destination);

            System.out.print("Preço do trecho: ");
            String priceInput = sc.nextLine();
            if (isQuitting(priceInput)) { return; }

            double price = convertPrice(priceInput);

            LocalDateTime departureAt = readDateTime("Data e horário de saída de " + origin + " (dd-MM-yyyy HH-mm): ");
            if (departureAt == null) { return; }

            LocalDateTime arrivalAt = readDateTime("Data e horário de chegada em " + destination + " (dd-MM-yyyy HH-mm): ");
            if (arrivalAt == null) { return; }

            if(departureAt.isAfter(arrivalAt)){
                System.out.println("A data e hora de chegada não pode ser antes da data de saída.");
                return;
            }

            segments.add(driverClient.createSegmentRequest(origin, destination, price, departureAt, arrivalAt));
        }

        String response = driverClient.publishRide(seats, segments);

        System.out.println(response);
    }

    public List<RideDTO.Response> showDriverRides (){
        List<RideDTO.Response> rides = driverClient.getRidesByDriver();

        if (rides.isEmpty()){
            System.out.println("Você não possui caronas cadastradas.");
            return null;
        }

        System.out.println("Veja abaixo todas as suas caronas cadastradas.");
        for (int i = 0; i<rides.size(); i++) {
            RideDTO.Response ride = rides.get(i);
            List<SegmentDTO.Response> segments =  ride.segments();

            System.out.println("\nViagem " + (i+1)
                    + " | Saída: " + dateTime(ride.departureAt())
                    + " | Chegada : " + dateTime(ride.segments().getLast().arrivalAt()));

            System.out.println("Trechos da viagem:");

            for (SegmentDTO.Response segment : segments) {
                System.out.println("    " + segment.origin() + " → " + segment.destination());
                System.out.println("    Preço: R$" + segment.price());

                if (segment.availableSeats() == 0){
                    System.out.println("    Status: LOTADO.\n");
                } else {
                    System.out.println("    Status: " + ride.seats() + "/" + segment.availableSeats() + " assentos disponíveis.\n");
                }
            }
        }

        return rides;
    }

    public void showDeleteRide(){
        List<RideDTO.Response> rides = showDriverRides();
        if (rides == null){ return; }

        Integer idx = readInteger("Escolha o número da viagem para deletar ou digite 'q para cancelar a operação.\n");
        if (idx == null) { return; }

        if (idx-1 < 0 || idx-1 >= rides.size()) {
            System.out.println("ERRO: Escolha o número válido de uma viagem.");
            return;
        }
        System.out.println("Todas as reservas desta carona serão canceladas e os passageiros serão reembolsados integralmente.");
        System.out.println("Se faltar menos que o prazo de cancelamento para a partida, será registrado um cancelamento tardio na sua reputação.");

        RideDTO.Response ride = rides.get(idx-1);
        String response = driverClient.deleteRide(ride.id());

        System.out.println(response);
    }

    private void showBalance(){
        BigInteger balance = driverClient.getBalance();
        if (balance == null){
            System.out.println("Não foi possível consultar seu saldo.");
            return;
        }
        System.out.printf("Saldo: R$ %.2f%n", new BigDecimal(balance).movePointLeft(2));
    }

    private List<DriverReservation> showDriverReservations(){
        List<DriverReservation> reservations = driverClient.listReservations();
        if (reservations == null || reservations.isEmpty()){
            System.out.println("Não há reservas nos seus trechos.");
            return null;
        }

        System.out.println("\n=== Reservas nos seus trechos ===\n");
        for (int i = 0; i < reservations.size(); i++) {
            DriverReservation reservation = reservations.get(i);
            System.out.println((i+1) + "- " + reservation.origin() + " → " + reservation.destination()
                    + " | saída " + reservation.departureAt() + " | chegada " + reservation.arrivalAt());
            System.out.println("      | Passageiro: " + driverClient.getUserName(reservation.passengerId()));
            System.out.println("      Situação: " + statusText(reservation.status()) + "\n");
        }

        return reservations;
    }

    private void showReleasePendingPayments(){
        System.out.println("Liberando os pagamentos dos trechos cujo prazo de confirmação já terminou...");
        System.out.println(driverClient.releasePendingPayments());
    }

    private void showReportPassenger(){
        List<DriverReservation> reservations = showDriverReservations();
        if (reservations == null){ return; }

        Integer idx = readInteger("Digite o número da reserva para denunciar o passageiro ou digite 'q' para cancelar.\n");
        if (idx == null){ return; }

        if (idx-1 < 0 || idx-1 >= reservations.size()) {
            System.out.println("ERRO: Escolha o número válido de uma reserva.");
            return;
        }
        DriverReservation reservation = reservations.get(idx-1);

        System.out.println("Digite o motivo da denúncia:");
        System.out.println("1- Comportamento");
        System.out.println("2- Segurança");
        System.out.println("3- Fraude");
        System.out.println("4- Outro");
        Integer reason = readInteger("Digite o número do motivo da denúncia ou digite 'q' para cancelar.\n");
        if (reason == null){ return; }

        System.out.println("Digite uma descrição para a denúncia (ou deixe em branco):");
        String description = sc.nextLine();

        System.out.println(driverClient.reportPassenger(reservation.reservationId(), reservation.segmentIdx(), reason, description));
    }

    private void showReputation(){
        ReputationSummary summary = driverClient.getReputation();
        if (summary == null){
            System.out.println("Não foi possível consultar sua reputação.");
            return;
        }

        System.out.println("\n=== Minha reputação ===");
        System.out.println("Nota média: " + summary.averageGrade() + " (" + summary.totalEvaluations() + " avaliações)");
        System.out.println("Cancelamentos tardios: " + summary.lateCancellations());
        System.out.println("Denúncias recebidas: " + summary.reportsReceived());
    }

    private String statusText(Segment.Status status){
        return switch (status) {
            case HELD -> "Valor retido, aguardando a viagem";
            case PRESENCE_CONFIRMED -> "Presença confirmada, pagamento a liberar";
            case PAYMENT_CONFIRMED -> "Pagamento recebido";
            case PAID_WITHOUT_CONFIRMATION -> "Pagamento recebido, passageiro não confirmou presença";
            case REFUNDED -> "Valor devolvido ao passageiro";
            default -> status.name();
        };
    }
}
