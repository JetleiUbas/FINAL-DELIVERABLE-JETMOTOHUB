package ui;

import dao.*;
import model.User;
import java.sql.SQLException;
import java.util.*;

public final class CustomerMenu {
    private final Scanner scanner;
    private final User user;
    private final SaleDao sales = new SaleDao();

    public CustomerMenu(Scanner scanner, User user) {
        this.scanner = scanner;
        this.user = user;
    }

    public void show() {
        while (true) {
            System.out.println("\n===== CUSTOMER MENU (Your ID: " + user.id() + ") =====\n1. Browse/Search Parts\n"
                    + "2. View Part Details\n3. Buy Parts\n4. My Purchase History\n5. View My Receipt\n6. Logout");
            System.out.print("Choose: ");
            switch (scanner.nextLine().trim()) {
                case "1" -> new SearchPartsScreen(scanner, user.id()).show();
                case "2" -> details();
                case "3" -> buy();
                case "4" -> sales.printSales(user.id());
                case "5" -> {
                    int id = readId("Sale ID: ");
                    if (id > 0) sales.printReceipt(id, user.id());
                }
                case "6" -> {
                    new ActivityLogDao().logAction(user.id(), "USER_LOGOUT", "User [" + user.id() + "] logged out");
                    return;
                }
                default -> System.out.println("Invalid choice.");
            }
        }
    }

    private void buy() {
        new SearchPartsScreen(scanner, user.id()).show();
        Map<Integer, Integer> cart = new LinkedHashMap<>();
        double total = 0;
        while (true) {
            int id = readId("Part ID to buy (0 = done): ");
            if (id == 0) break;
            Object[] part = sales.findPart(id);
            if (part == null) {
                System.out.println("Part not found.");
                continue;
            }
            int left = ((Number) part[2]).intValue() - cart.getOrDefault(id, 0);
            if (left <= 0) {
                System.out.println("Out of stock.");
                continue;
            }
            int qty = readId("Quantity: ");
            if (qty <= 0 || qty > left) {
                System.out.println("Enter 1 to " + left + ".");
                continue;
            }
            cart.merge(id, qty, Integer::sum);
            total += qty * ((Number) part[1]).doubleValue();
            System.out.printf("Added %s. Total: PHP %.2f%n", part[0], total);
        }
        if (cart.isEmpty()) return;
        System.out.print("Confirm purchase? (Y/N): ");
        if (!scanner.nextLine().trim().equalsIgnoreCase("Y")) {
            System.out.println("Purchase cancelled.");
            return;
        }
        try {
            int saleId = sales.checkout(user.id(), user.id(), cart);
            new ActivityLogDao().logAction(user.id(), "SALE_RECORDED", "Customer purchase, sale #" + saleId);
            sales.printReceipt(saleId, user.id());
        } catch (SQLException e) {
            System.out.println("Purchase failed: " + e.getMessage());
        }
    }

    private void details() {
        Object[] p = sales.findPart(readId("Part ID: "));
        if (p == null) System.out.println("Part not found.");
        else System.out.println(p[0] + "\nCategory: " + p[3] + "\nBrand: " + p[4] + "\nPrice: PHP " + p[1]
                + "\nStock: " + p[2] + "\nDescription: " + p[5]);
    }

    private int readId(String prompt) {
        System.out.print(prompt);
        try {
            return Integer.parseInt(scanner.nextLine().trim());
        } catch (NumberFormatException e) {
            System.out.println("Invalid ID.");
            return -1;
        }
    }
}
