import java.util.HashMap;
import java.util.Map;
abstract class User extends Entity {
    private String username;
    private String password;
    //private UserRole role
    Map<String, String> account=new HashMap<>();
    private String InUse=null;
    User(String id, String username, String password){
        super(id);
        this.username=username;
        this.password=password;
    }
    public boolean LogIn(String username, String password){
        if(account.containsKey(username) & account.containsValue(password)){
            System.out.println("Bạn đã đăng  nhập thành công");
            InUse=username;
            return true;
        }else{
            System.out.println("Sai tài khoản hăojc mật khẩu");
            return false;
        }
    }
    public void LogOut(){
        if(InUse!=null){
            System.out.println("Đăng xuất thành công");
            InUse=null;
        }else{
            System.out.println("Hiện không có tài khoản");
        }
    }
    public boolean IsInUse(){
        return null!=null;
    }
    public String getUsername(){
        return username;
    }
    abstract void printInfo();
}
