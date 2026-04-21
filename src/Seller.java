import java.util.List;
import java.util.Scanner;

public class Seller extends User {
    private List<Item> itemsForSale;
    private double revenue;
    Scanner scanner = new Scanner(System.in);

    Seller(String id, String username, String password) {
        super(id, username, password);
    }

    public void createItem(String type) {
        if (type.equals("art")) {        //String id, String name, double startPrice, String artist, int year
            String id = scanner.nextLine();
            String name = scanner.nextLine();
            double startPrice = scanner.nextDouble();
            String artist = scanner.nextLine();
            int year = scanner.nextInt();
            Item art = new Art(id, name, startPrice, artist, year);
            itemsForSale.add(art);
        } else if (type.equals("vehicle")) {       //String id, String name, double startPrice, String model, int year
            String id = scanner.nextLine();
            String name = scanner.nextLine();
            double startPrice = scanner.nextDouble();
            String model = scanner.nextLine();
            int year = scanner.nextInt();
            Item vehicle = new Vehicle(id, name, startPrice, model, year);
            itemsForSale.add(vehicle);
        } else if (type.equals("electronics")) {
            String id = scanner.nextLine();
            String name = scanner.nextLine();
            double startPrice = scanner.nextDouble();
            String brand = scanner.nextLine();
            String model = scanner.nextLine();
            Item electronics = new Electronics(id, name, startPrice, brand, model);
            itemsForSale.add(electronics);
        }

    }

    public void removeItem(String item) {
        itemsForSale.removeIf(name -> name.getId().equals(item));
    }

    public String getItemForSale() {
        return itemsForSale.toString();
    }

    public double getRevenue() {
        return
    }

    @Override
    public void printInfo() {
        System.out.println("");
    }

}
