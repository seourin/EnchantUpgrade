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
import org.bukkit.event.enchantment.EnchantItemEvent;
import org.bukkit.event.enchantment.PrepareItemEnchantEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * 인첸트 테이블 전용 처리
 *  - 바닐라 인첸트 기능 제거
 *  - 아이템 칸의 장비를 인첸트 북(커서)으로 클릭하면, 기존 인첸트를 모두 지우고
 *    (누적 X) 랜덤한 개수(min-count ~ max-count)의 인첸트를 새로 부여한다.
 */
public final class EnchantListener implements Listener {

    private final EnchantUpgradePlugin plugin;
    private final Random random = new Random();

    public EnchantListener(EnchantUpgradePlugin plugin) {
        this.plugin = plugin;
    }

    // ------------------------------------------------------------
    // 바닐라 인첸트 기능 제거
    // ------------------------------------------------------------
    @EventHandler
    public void onPrepareEnchant(PrepareItemEnchantEvent e) {
        e.setCancelled(true);
    }

    @EventHandler
    public void onEnchantItem(EnchantItemEvent e) {
        e.setCancelled(true);
    }

    // ------------------------------------------------------------
    // 인첸트 북 사용
    // ------------------------------------------------------------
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

        // 복사본에서 작업: 부여에 실패하면 원본 인첸트도, 책도 그대로 유지된다.
        ItemStack result = target.clone();
        for (Enchantment old : new ArrayList<>(result.getEnchantments().keySet())) {
            result.removeEnchantment(old);
        }

        List<Component> added = applyRandom(result);
        if (added.isEmpty()) {
            player.sendMessage(Component.text("이 아이템에 부여할 수 있는 인첸트가 없습니다.", NamedTextColor.RED));
            return;
        }

        // 책 1개 소모
        ItemStack book = cursor.clone();
        book.setAmount(book.getAmount() - 1);
        player.setItemOnCursor(book.getAmount() <= 0 ? null : book);

        e.getView().getTopInventory().setItem(0, result);
        player.playSound(player.getLocation(), Sound.BLOCK_ENCHANTMENT_TABLE_USE, 1.0f, 1.0f);
        player.sendMessage(Component.text("기존 인첸트가 사라지고 새로운 인첸트 " + added.size() + "개가 부여되었습니다:",
                NamedTextColor.LIGHT_PURPLE));
        for (Component c : added) {
            player.sendMessage(Component.text(" - ", NamedTextColor.GRAY).append(c));
        }
    }

    // ------------------------------------------------------------
    // 랜덤 부여
    // ------------------------------------------------------------
    /** min-count ~ max-count 사이의 랜덤 개수만큼 부여(+확률적으로 저주 1개). 부여된 인첸트 이름 목록 반환 */
    private List<Component> applyRandom(ItemStack item) {
        List<Component> added = new ArrayList<>();
        int min = Math.max(1, plugin.getConfig().getInt("enchanting.min-count", 1));
        int max = Math.max(min, plugin.getConfig().getInt("enchanting.max-count", 7));
        double curseChance = plugin.getConfig().getDouble("enchanting.curse-chance", 0.01);

        int count = min + random.nextInt(max - min + 1);
        for (int i = 0; i < count; i++) {
            if (!addOne(item, false, added)) {
                break; // 더 붙일 수 있는 인첸트가 없음
            }
        }
        if (!added.isEmpty() && random.nextDouble() < curseChance) {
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
        boolean ignore = plugin.getConfig().getBoolean("enchanting.ignore-restrictions", false);
        List<Enchantment> list = new ArrayList<>();
        Registry<Enchantment> registry = RegistryAccess.registryAccess().getRegistry(RegistryKey.ENCHANTMENT);
        for (Enchantment en : registry) {
            boolean isCurse = en.getKey().getKey().endsWith("_curse");
            if (isCurse != curse) {
                continue;
            }
            if (item.containsEnchantment(en)) {
                continue;
            }
            if (!ignore) {
                if (!en.canEnchantItem(item)) {
                    continue;
                }
                boolean conflict = false;
                for (Enchantment existing : item.getEnchantments().keySet()) {
                    if (en.conflictsWith(existing)) {
                        conflict = true;
                        break;
                    }
                }
                if (conflict) {
                    continue;
                }
            }
            list.add(en);
        }
        return list;
    }
}
