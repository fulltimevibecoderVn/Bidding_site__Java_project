import java.util.List;

public class Bidder extends User{
    private List<BidTransaction> bidHistory;
    private double balance;
    private List<AutoBid> autoBids;
    Bidder(String id, String username, String password){
        super(id, username, password);
    }
    public boolean placeBid(Auction auction, double amount){
        //chua co j
        return true;
    }
    public void setAutoBids(Auction auction, double maxBid, double increment){
        //chua co j
    }
    public void removeAutoBid(String auctionId){
        //chua co j
    }
    public List<BidTransaction> getBidHistory(){

    }
    public double getBalance() {
        return balance;
    }
    public void addBalance(double amount){
        balance+=amount;
    }
    public void printInfo(){
        System.out.println("");
    }
}
