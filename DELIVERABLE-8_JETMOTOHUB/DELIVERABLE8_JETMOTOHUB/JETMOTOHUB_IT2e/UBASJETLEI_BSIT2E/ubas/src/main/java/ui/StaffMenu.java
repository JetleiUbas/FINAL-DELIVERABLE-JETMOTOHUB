package ui;

import dao.*;
import model.User;
import java.sql.SQLException;
import java.util.*;

public final class StaffMenu {
    private final Scanner scanner;
    private final User user;
    private final SaleDao sales = new SaleDao();
    private final ActivityLogDao logs = new ActivityLogDao();

    public StaffMenu(Scanner scanner, User user) {
        this.scanner = scanner;
        this.user = user;
    }

    public void show() {
        while (true) {
            System.out.println("\n===== STAFF MENU =====\n1. Search Parts\n2. New Sale (POS)\n3. Add Part\n"
                    + "4. Update Part Price/Stock\n5. View Sales Records\n6. View Receipt\n7. Logout");
            switch (text("Choose: ")) {
                case "1" -> new SearchPartsScreen(scanner, user.id()).show();
                case "2" -> newSale();
                case "3" -> addPart();
                case "4" -> updatePart();
                case "5" -> sales.printSales(0);
                case "6" -> sales.printReceipt((int) number("Sale ID: "), 0);
                case "7" -> {
                    logs.logAction(user.id(), "USER_LOGOUT", "User [" + user.id() + "] logged out");
                    return;
                }
                default -> System.out.println("Invalid choice.");
            }
        }
    }

    private void newSale() {
        int customer = (int) number("Customer user ID (0 = walk-in): ");
        if (customer != 0 && !sales.isCustomer(customer)) {
            System.out.println("No approved customer with that ID.");
            return;
        }
        new SearchPartsScreen(scanner, user.id()).show();
        Map<Integer, Integer> cart = new LinkedHashMap<>();
        double total = 0;
        while (true) {
            int id = (int) number("Part ID to add (0 = done): ");
            if (id == 0) break;
            Object[] part = sales.findPart(id);
            if (part == null) {
                System.out.println("Part not found.");
                continue;
            }
            int qty = (int) number("Quantity: ");
            int left = ((Number) part[2]).intValue() - cart.getOrDefault(id, 0);
            if (qty <= 0 || qty > left) {
                System.out.println("Enter 1 to " + left + ".");
                continue;
            }
            cart.merge(id, qty, Integer::sum);
            total += qty * ((Number) part[1]).doubleValue();
            System.out.printf("Added %s. Total: PHP %.2f%n", part[0], total);
        }
        if (cart.isEmpty() || !text("Confirm sale? (Y/N): ").equalsIgnoreCase("Y")) {
            System.out.println("Sale cancelled.");
            return;
        }
        try {
            int saleId = sales.checkout(customer, user.id(), cart);
            logs.logAction(user.id(), "SALE_RECORDED", "Recorded sale #" + saleId);
            sales.printReceipt(saleId, 0);
        } catch (SQLException e) {
            System.out.println("Sale failed: " + e.getMessage());
        }
    }

    private void addPart() {
        String name = text("Part name: ");
        if (name.isEmpty()) {
            System.out.println("Name cannot be empty.");
            return;
        }
        String category = text("Category: "), brand = text("Brand: ");
        double price = number("Price: ");
        int stock = (int) number("Stock: ");
        if (sales.addPart(name, category, brand, price, stock, text("Description: "))) {
            logs.logAction(user.id(), "PART_ADDED", "Added part " + name);
            System.out.println("Part added.");
        }
    }

    private void updatePart() {
        int id = (int) number("Part ID: ");
        Object[] part = sales.findPart(id);
        if (part == null) {
            System.out.println("Part not found.");
            return;
        }
        System.out.println(part[0] + " | Price: " + part[1] + " | Stock: " + part[2]);
        if (sales.updatePart(id, number("New price: "), (int) number("New stock: "))) {
            logs.logAction(user.id(), "PART_UPDATED", "Updated part #" + id);
            System.out.println("Part updated.");
        }
    }

    private String text(String prompt) {
        System.out.print(prompt);
        return scanner.nextLine().trim();
    }

    /** Repeats until a number that is zero or higher is entered. */
    private double number(String prompt) {
        while (true) {
            try {
                double value = Double.parseDouble(text(prompt));
                if (value >= 0 && value <= 1_000_000) return value;
            } catch (NumberFormatException ignored) {
                // ask again
            }
            System.out.println("Enter a valid number (0 or higher).");
        }
    }
}
