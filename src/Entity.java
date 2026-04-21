import java.time.LocalDateTime;
import java.util.List;
abstract class Entity {
    private String id;
    private LocalDateTime CreatedAt;
    private LocalDateTime UpdatedAt;

    Entity(String id) {
        this.id=id;
    }

    void id(String id){
        this.id=id;
    }

    public String getId() {
        return id;
    }

    public LocalDateTime getCreatedAt() {
        return CreatedAt;
    }

    public LocalDateTime getUpdatedAt() {
        return UpdatedAt;
    }
    abstract void printInfo();
}
