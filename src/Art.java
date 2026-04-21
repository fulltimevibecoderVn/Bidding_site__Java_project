public class Art extends Item{
    private String artist;
    private int year;
    Art(String id, String name, double startPrice, String artist, int year){
        super(name, id, startPrice);
        this.artist=artist;
        this.year=year;
    }
    public String getArtist(){
        return artist;
    }
    public int getYear(){
        return year;
    }
    void printInfo(){
        System.out.println("");
    }
    String getSpecificDetails(){
        return("");
    }


}
