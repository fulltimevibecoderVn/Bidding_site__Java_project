
abstract class Item extends Entity{
 //#String name
    // String description
    // #double startPrice
    // #String sellerId
    // #ItemCategory category

    private String name;
    private String description;
    private double startPice;
    private String sellerId;

    Item(String name, String id, double startPrice){
        super(id);
        this.name=name;
        this.startPice=startPrice;
    }
    public String getName(){
        return name;
    }
    public String getDesciption(){
        return description;
    }
    public double getStartPice(){
        return startPice;
    }

    public String getSellerId() {
        return sellerId;
    }

    public void setDescription(String description) {
        this.description = description;
    }
    abstract String getSpecificDetails();
}

