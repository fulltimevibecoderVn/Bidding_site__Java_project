package com.bidvault;

import com.bidvault.ITEM_HIERACHY.*;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit test cho Item Hierarchy.
 * Test: Electronics, Art, Vehicle kế thừa từ Item
 */
class ItemHierarchyTest {

    // ── Electronics ──────────────────────────────────────────────

    @Test
    @DisplayName("Tạo Electronics với thông tin đúng")
    void electronicsCreatedCorrectly() {
        Electronics e = new Electronics("Laptop Dell XPS", 15_000_000, "Dell");
        assertEquals("Laptop Dell XPS", e.getName());
        assertEquals(15_000_000, e.getStartPrice());
        assertEquals(ItemCategory.ELECTRONICS, e.getCategory());
        assertNotNull(e.getId());
    }

    @Test
    @DisplayName("Electronics printInfo không ném exception")
    void electronicsPrintInfoWorks() {
        Electronics e = new Electronics("iPhone 15", 25_000_000, "Apple");
        assertDoesNotThrow(() -> e.printInfo());
    }

    // ── Art ──────────────────────────────────────────────────────

    @Test
    @DisplayName("Tạo Art với thông tin đúng")
    void artCreatedCorrectly() {
        Art a = new Art("Tranh Sơn Mài", 5_000_000, "Nguyen Van A");
        assertEquals("Tranh Sơn Mài", a.getName());
        assertEquals(5_000_000, a.getStartPrice());
        assertEquals(ItemCategory.ART, a.getCategory());
    }

    @Test
    @DisplayName("Art printInfo không ném exception")
    void artPrintInfoWorks() {
        Art a = new Art("Tượng Gốm", 3_000_000, "Unknown");
        assertDoesNotThrow(() -> a.printInfo());
    }

    // ── Vehicle ──────────────────────────────────────────────────

    @Test
    @DisplayName("Tạo Vehicle với thông tin đúng")
    void vehicleCreatedCorrectly() {
        Vehicle v = new Vehicle("Honda Wave", 18_000_000, "Honda");
        assertEquals("Honda Wave", v.getName());
        assertEquals(18_000_000, v.getStartPrice());
        assertEquals(ItemCategory.VEHICLE, v.getCategory());
    }

    // ── Polymorphism ─────────────────────────────────────────────

    @Test
    @DisplayName("Đa hình: cả 3 loại đều là Item")
    void allAreItems() {
        Item[] items = {
            new Electronics("PC", 10_000_000, "Asus"),
            new Art("Painting", 2_000_000, "Artist"),
            new Vehicle("Car", 500_000_000, "Toyota")
        };
        for (Item item : items) {
            assertNotNull(item.getId());
            assertTrue(item.getStartPrice() > 0);
            assertDoesNotThrow(() -> item.printInfo());
        }
    }

    @Test
    @DisplayName("Mỗi loại có category khác nhau")
    void eachTypeHasCorrectCategory() {
        assertEquals(ItemCategory.ELECTRONICS, new Electronics("X", 1, "B").getCategory());
        assertEquals(ItemCategory.ART,         new Art("X", 1, "B").getCategory());
        assertEquals(ItemCategory.VEHICLE,     new Vehicle("X", 1, "B").getCategory());
    }

    // ── Setter ───────────────────────────────────────────────────

    @Test
    @DisplayName("setSellerId lưu đúng giá trị")
    void setSellerIdWorks() {
        Electronics e = new Electronics("Test", 1_000_000, "Brand");
        e.setSellerId("seller-123");
        assertEquals("seller-123", e.getSellerId());
    }

    @Test
    @DisplayName("setDescription lưu đúng giá trị")
    void setDescriptionWorks() {
        Electronics e = new Electronics("Test", 1_000_000, "Brand");
        e.setDescription("Mô tả sản phẩm");
        assertEquals("Mô tả sản phẩm", e.getDescription());
    }

    @Test
    @DisplayName("setName cập nhật tên mới")
    void setNameWorks() {
        Electronics e = new Electronics("Ten cu", 1_000_000, "Brand");
        e.setName("Ten moi");
        assertEquals("Ten moi", e.getName());
    }

    @Test
    @DisplayName("setStartPrice cập nhật giá mới")
    void setStartPriceWorks() {
        Electronics e = new Electronics("Test", 1_000_000, "Brand");
        e.setStartPrice(2_000_000);
        assertEquals(2_000_000, e.getStartPrice());
    }

    // ── Factory (ItemFactory) ────────────────────────────────────

    @Test
    @DisplayName("ItemFactory tạo đúng loại item theo category")
    void itemFactoryCreatesCorrectType() {
        Map<String, Object> pElec = new HashMap<>(); pElec.put("brand", "Dell");
        Map<String, Object> pArt  = new HashMap<>(); pArt.put("artist", "Artist");
        Map<String, Object> pVeh  = new HashMap<>(); pVeh.put("make", "Honda");

        Item elec = com.bidvault.AUCTION_CORE.ItemFactory
                .createItem(ItemCategory.ELECTRONICS, "Laptop", 10_000_000, pElec);
        Item art  = com.bidvault.AUCTION_CORE.ItemFactory
                .createItem(ItemCategory.ART, "Tranh", 5_000_000, pArt);
        Item veh  = com.bidvault.AUCTION_CORE.ItemFactory
                .createItem(ItemCategory.VEHICLE, "Xe", 100_000_000, pVeh);

        assertInstanceOf(Electronics.class, elec);
        assertInstanceOf(Art.class,         art);
        assertInstanceOf(Vehicle.class,     veh);
    }
}
