
package me.gimenez.client.view;

import me.gimenez.server.blockchain.AuditService;

import java.util.Scanner;
import java.util.UUID;

public class AuditApp {

    private final AuditService auditService;
    private final Scanner sc;

    public AuditApp(Scanner sc) {
        this.sc = sc;
        this.auditService = new AuditService();
    }

    public void start() {

        while (true) {
            System.out.println("\n========== AUDITORIA BLOCKCHAIN ==========");
            System.out.println("1 - Auditar itinerário");
            System.out.println("2 - Auditar saldo");
            System.out.println("3 - Auditar usuário");
            System.out.println("q - Voltar ao menu principal");

            System.out.print("Escolha: ");
            String choice = sc.nextLine();

            try {
                switch (choice) {
                    case "1" -> auditReservation();
                    case "2" -> auditBalance();
                    case "3" -> auditUser();
                    case "q", "Q" -> {
                        return;
                    }
                    default -> System.out.println("Opção inválida.");
                }
            } catch (Exception e) {
                System.out.println(
                        "Falha na auditoria: " + e.getMessage()
                );
            }
        }
    }

    private void auditReservation() throws Exception {
        System.out.print("Digite o UUID do itinerário: ");
        String id = sc.nextLine();

        auditService.auditReservation(UUID.fromString(id));
    }

    private void auditBalance() throws Exception {
        System.out.print("Digite o endereço da carteira: ");
        String address = sc.nextLine();

        auditService.auditBalance(address);
    }

    private void auditUser() throws Exception {
        System.out.print("Digite o endereço da carteira do usuário: ");
        String address = sc.nextLine();

        auditService.auditUser(address);
    }

    public void close() {
        auditService.close();
    }
}
