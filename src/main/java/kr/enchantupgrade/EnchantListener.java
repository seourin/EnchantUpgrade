package kr.enchantupgrade;

import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * 인첸트 테이블을 연 상태에서, 아이템 칸의 장비를 인첸트 북(커서)으로 클릭하면
 * 랜덤한 인첸트를 부여한다.
 */
public final class EnchantListener implements Listener {

    private final EnchantUpgradePlugin plugin;
    private final Random random = new Random();

    public EnchantListener(EnchantUpgradePlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (e.getInventory().getType() != InventoryType.ENCHANTING) {
            return;
        }
        if (e.getRawSlot() != 0) { // 인첸트 테이블의 아이템 칸
            return;
        }
        ItemStack cursor = e.getCursor();
        if (!Items.isBook(cursor)) {
            return;
        }
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player player)) {
            return;
        }

        ItemStack target = e.getCurrentItem();
        if (target == null || target.getType().isAir()) {
            player.sendMessage(Component.text("먼저 인첸트 테이블의 아이템 칸에 장비를 올려놓으세요.", NamedTextColor.RED));
            return;
        }
        if (target.getType() == Material.BOOK || target.getType() == Material.ENCHANTED_BOOK || Items.isCustom(target)) {
            player.sendMessage(Component.text("이 아이템에는 사용할 수 없습니다.", NamedTextColor.RED));
            return;
        }

        int max = plugin.getConfig().getInt("enchanting.max-enchantments", 8);
        if (target.getEnchantments().size() >= max) {
            player.sendMessage(Component.text("이미 최대 인첸트 개수(" + max + "개)에 도달했습니다.", NamedTextColor.RED));
            return;
        }

        List<Component> added = applyRandom(target, max);
        if (added.isEmpty()) {
            player.sendMessage(Component.text("이 아이템에 더 부여할 수 있는 인첸트가 없습니다.", NamedTextColor.RED));
            return;
        }

        // 책 1개 소모
        ItemStack book = cursor.clone();
        book.setAmount(book.getAmount() - 1);
        player.setItemOnCursor(book.getAmount() <= 0 ? null : book);

        e.getView().getTopInventory().setItem(0, target);
        player.playSound(player.getLocation(), Sound.BLOCK_ENCHANTMENT_TABLE_USE, 1.0f, 1.0f);
        player.sendMessage(Component.text("인첸트가 부여되었습니다:", NamedTextColor.LIGHT_PURPLE));
        for (Component c : added) {
            player.sendMessage(Component.text(" - ", NamedTextColor.GRAY).append(c));
        }
    }

    /** 랜덤 인첸트 1개(+확률적으로 추가/저주)를 부여하고, 부여된 인첸트 이름 목록을 반환 */
    private List<Component> applyRandom(ItemStack item, int max) {
        List<Component> added = new ArrayList<>();
        double extraChance = plugin.getConfig().getDouble("enchanting.extra-enchant-chance", 0.10);
        double curseChance = plugin.getConfig().getDouble("enchanting.curse-chance", 0.01);

        // 기본 1개
        if (!addOne(item, false, added)) {
            return added;
        }
        // 추가 인첸트
        while (item.getEnchantments().size() < max && random.nextDouble() < extraChance) {
            if (!addOne(item, false, added)) {
                break;
            }
        }
        // 저주
        if (item.getEnchantments().size() < max && random.nextDouble() < curseChance) {
            addOne(item, true, added);
        }
        return added;
    }

    private boolean addOne(ItemStack item, boolean curse, List<Component> added) {
        List<Enchantment> candidates = candidates(item, curse);
        if (candidates.isEmpty()) {
            return false;
        }
        Enchantment en = candidates.get(random.nextInt(candidates.size()));
        int level = 1 + random.nextInt(Math.max(1, en.getMaxLevel()));
        item.addUnsafeEnchantment(en, level);
        added.add(en.displayName(level));
        return true;
    }

    private List<Enchantment> candidates(ItemStack item, boolean curse) {
        List<Enchantment> list = new ArrayList<>();
        Registry<Enchantment> registry = RegistryAccess.registryAccess().getRegistry(RegistryKey.ENCHANTMENT);
        for (Enchantment en : registry) {
            boolean isCurse = en.getKey().getKey().endsWith("_curse");
            if (isCurse != curse) {
                continue;
            }
            if (!en.canEnchantItem(item) || item.containsEnchantment(en)) {
                continue;
            }
            boolean conflict = false;
            for (Enchantment existing : item.getEnchantments().keySet()) {
                if (en.conflictsWith(existing)) {
                    conflict = true;
                    break;
                }
            }
            if (!conflict) {
                list.add(en);
            }
        }
        return list;
    }
}
