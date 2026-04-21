public class Electronics extends Item {
    private String brand;
    private String model;


    Electronics(String id, String name, double startPrice, String brand, String model) {
        super(name, id, startPrice);
        this.brand = brand;
        this.model=model;
    }

    public String getBrand() {
        return brand;
    }

    @Override
    void printInfo() {
        System.out.println("");
    }

    @Override
    String getSpecificDetails() {
        return "";
    }
}

