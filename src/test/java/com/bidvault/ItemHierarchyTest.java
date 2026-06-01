package com.bidvault;

import com.bidvault.domain.item.*;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit test cho Item Hierarchy — kiểm tra OOP Inheritance và Polymorphism.
 */
class ItemHierarchyTest {

    @Test
    @DisplayName("Tạo Electronics với thông tin đúng")
    void electronicsCreatedCorrectly() {
        Electronics e = new Electronics("Laptop Dell XPS", 15_000_000);
        assertEquals("Laptop Dell XPS", e.getName());
        assertEquals(15_000_000, e.getStartPrice());
        assertEquals(ItemCategory.ELECTRONICS, e.getCategory());
        assertNotNull(e.getId());
    }

    @Test
    @DisplayName("Electronics printInfo không ném exception")
    void electronicsPrintInfoWorks() {
        Electronics e = new Electronics("iPhone 15", 25_000_000);
        assertDoesNotThrow(() -> e.printInfo());
    }

    @Test
    @DisplayName("Tạo Art với thông tin đúng")
    void artCreatedCorrectly() {
        Art a = new Art("Tranh Sơn Mài", 5_000_000);
        assertEquals("Tranh Sơn Mài", a.getName());
        assertEquals(5_000_000, a.getStartPrice());
        assertEquals(ItemCategory.ART, a.getCategory());
    }

    @Test
    @DisplayName("Art printInfo không ném exception")
    void artPrintInfoWorks() {
        Art a = new Art("Tượng Gốm", 3_000_000);
        assertDoesNotThrow(() -> a.printInfo());
    }

    @Test
    @DisplayName("Tạo Vehicle với thông tin đúng")
    void vehicleCreatedCorrectly() {
        Vehicle v = new Vehicle("Honda Wave", 18_000_000);
        assertEquals("Honda Wave", v.getName());
        assertEquals(18_000_000, v.getStartPrice());
        assertEquals(ItemCategory.VEHICLE, v.getCategory());
    }

    @Test
    @DisplayName("Đa hình: cả 3 loại đều là Item")
    void allAreItems() {
        Item[] items = {
            new Electronics("PC", 10_000_000),
            new Art("Painting", 2_000_000),
            new Vehicle("Car", 500_000_000)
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
        assertEquals(ItemCategory.ELECTRONICS, new Electronics("X", 1).getCategory());
        assertEquals(ItemCategory.ART,         new Art("X", 1).getCategory());
        assertEquals(ItemCategory.VEHICLE,     new Vehicle("X", 1).getCategory());
    }

    @Test
    @DisplayName("setSellerId lưu đúng giá trị")
    void setSellerIdWorks() {
        Electronics e = new Electronics("Test", 1_000_000);
        e.setSellerId("seller-123");
        assertEquals("seller-123", e.getSellerId());
    }

    @Test
    @DisplayName("setDescription lưu đúng giá trị")
    void setDescriptionWorks() {
        Electronics e = new Electronics("Test", 1_000_000);
        e.setDescription("Mô tả sản phẩm");
        assertEquals("Mô tả sản phẩm", e.getDescription());
    }

    @Test
    @DisplayName("setName cập nhật tên mới")
    void setNameWorks() {
        Electronics e = new Electronics("Ten cu", 1_000_000);
        e.setName("Ten moi");
        assertEquals("Ten moi", e.getName());
    }

    @Test
    @DisplayName("setStartPrice cập nhật giá mới")
    void setStartPriceWorks() {
        Electronics e = new Electronics("Test", 1_000_000);
        e.setStartPrice(2_000_000);
        assertEquals(2_000_000, e.getStartPrice());
    }

    @Test
    @DisplayName("ItemFactory tạo đúng loại item theo category")
    void itemFactoryCreatesCorrectType() {
        Item elec = ItemFactory.createItem(ItemCategory.ELECTRONICS, "Laptop", 10_000_000, null);
        Item art  = ItemFactory.createItem(ItemCategory.ART,         "Tranh",  5_000_000,  null);
        Item veh  = ItemFactory.createItem(ItemCategory.VEHICLE,     "Xe",     100_000_000, null);

        assertInstanceOf(Electronics.class, elec);
        assertInstanceOf(Art.class,         art);
        assertInstanceOf(Vehicle.class,     veh);
    }
}
