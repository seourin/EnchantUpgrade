package kr.enchantupgrade;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;

/** 강화석(메아리 조각 모양)과 인첸트 북(책 모양) 아이템 생성/판별 */
public final class Items {

    public static NamespacedKey STONE_KEY;
    public static NamespacedKey BOOK_KEY;
    public static NamespacedKey LEVEL_KEY;
    public static NamespacedKey PREVIEW_KEY;

    private Items() {
    }

    public static void init(JavaPlugin plugin) {
        STONE_KEY = new NamespacedKey(plugin, "upgrade_stone");
        BOOK_KEY = new NamespacedKey(plugin, "enchant_book");
        LEVEL_KEY = new NamespacedKey(plugin, "upgrade_level");
        PREVIEW_KEY = new NamespacedKey(plugin, "upgrade_preview");
    }

    public static Component text(String s, NamedTextColor color) {
        return Component.text(s, color).decoration(TextDecoration.ITALIC, false);
    }

    public static ItemStack createStone(int amount) {
        ItemStack item = new ItemStack(Material.ECHO_SHARD, amount);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(text("강화석", NamedTextColor.AQUA));
        meta.lore(List.of(
                text("모루에서 장비와 함께 사용하면", NamedTextColor.GRAY),
                text("장비를 최대 10강까지 강화합니다.", NamedTextColor.GRAY)
        ));
        meta.setEnchantmentGlintOverride(true);
        meta.getPersistentDataContainer().set(STONE_KEY, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        return item;
    }

    public static ItemStack createBook(int amount) {
        ItemStack item = new ItemStack(Material.BOOK, amount);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(text("인첸트 북", NamedTextColor.LIGHT_PURPLE));
        meta.lore(List.of(
                text("인첸트 테이블을 연 상태에서", NamedTextColor.GRAY),
                text("아이템 칸의 장비를 이 책으로 클릭하면", NamedTextColor.GRAY),
                text("기존 인첸트가 사라지고", NamedTextColor.GRAY),
                text("새로운 랜덤 인첸트가 부여됩니다.", NamedTextColor.GRAY)
        ));
        meta.setEnchantmentGlintOverride(true);
        meta.getPersistentDataContainer().set(BOOK_KEY, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        return item;
    }

    private static boolean has(ItemStack item, Material type, NamespacedKey key) {
        if (item == null || item.getType() != type || !item.hasItemMeta()) {
            return false;
        }
        return item.getItemMeta().getPersistentDataContainer().has(key, PersistentDataType.BYTE);
    }

    public static boolean isStone(ItemStack item) {
        return has(item, Material.ECHO_SHARD, STONE_KEY);
    }

    public static boolean isBook(ItemStack item) {
        return has(item, Material.BOOK, BOOK_KEY);
    }

    public static boolean isPreview(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return false;
        }
        return item.getItemMeta().getPersistentDataContainer().has(PREVIEW_KEY, PersistentDataType.BYTE);
    }

    public static boolean isCustom(ItemStack item) {
        return isStone(item) || isBook(item);
    }
}
