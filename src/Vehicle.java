public class Vehicle extends Item {
    private String model;
    private int year;
    Vehicle(String id, String name, double startPrice, String model, int year){
        super(name, id, startPrice);
        this.model=model;
        this.year=year;
    }

    public String getModel() {
        return model;
    }

    public int getYear() {
        return year;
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
