package kr.enchantupgrade;

import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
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
 *  - 기존(바닐라) 인첸트 기능 제거
 *  - 아이템 칸의 아이템을 인첸트 북(커서)으로 클릭하면 기존 인첸트를 모두 없애고
 *    (적용 가능 여부와 상관없이) 모든 인첸트 중에서 랜덤으로 새로 부여
 */
public final class EnchantListener implements Listener {

    private final EnchantUpgradePlugin plugin;
    private final Random random = new Random();

    public EnchantListener(EnchantUpgradePlugin plugin) {
        this.plugin = plugin;
    }

    private static boolean isEmpty(ItemStack item) {
        return item == null || item.getType().isAir();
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
    // 클릭 처리
    // ------------------------------------------------------------
    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (e.getInventory().getType() != InventoryType.ENCHANTING) {
            return;
        }
        if (!(e.getWhoClicked() instanceof Player player)) {
            return;
        }
        int raw = e.getRawSlot();

        // 1) 인첸트 북으로 아이템 칸 클릭 -> 인첸트 적용
        if (raw == 0 && Items.isBook(e.getCursor())) {
            e.setCancelled(true);
            applyBook(e, player);
            return;
        }
    }

    // ------------------------------------------------------------
    // 인첸트 북 적용
    // ------------------------------------------------------------
    private void applyBook(InventoryClickEvent e, Player player) {
        ItemStack target = e.getCurrentItem();
        if (isEmpty(target)) {
            player.sendMessage(Component.text("먼저 인첸트 테이블의 아이템 칸에 아이템을 올려놓으세요.", NamedTextColor.RED));
            return;
        }
        if (Items.isCustom(target)) {
            player.sendMessage(Component.text("이 아이템에는 사용할 수 없습니다.", NamedTextColor.RED));
            return;
        }

        // 기존 인첸트 모두 제거
        for (Enchantment old : new ArrayList<>(target.getEnchantments().keySet())) {
            target.removeEnchantment(old);
        }

        int max = Math.max(1, plugin.getConfig().getInt("enchanting.max-enchantments", 8));
        List<Component> added = applyRandom(target, max);
        if (added.isEmpty()) {
            player.sendMessage(Component.text("부여할 수 있는 인첸트를 찾지 못했습니다.", NamedTextColor.RED));
            return;
        }

        // 책 1개 소모
        ItemStack book = e.getCursor().clone();
        book.setAmount(book.getAmount() - 1);
        player.setItemOnCursor(book.getAmount() <= 0 ? null : book);

        e.getView().getTopInventory().setItem(0, target);
        player.playSound(player.getLocation(), Sound.BLOCK_ENCHANTMENT_TABLE_USE, 1.0f, 1.0f);
        player.sendMessage(Component.text("기존 인첸트가 사라지고 새로운 인첸트가 부여되었습니다:", NamedTextColor.LIGHT_PURPLE));
        for (Component c : added) {
            player.sendMessage(Component.text(" - ", NamedTextColor.GRAY).append(c));
        }
    }

    /** 랜덤 인첸트 1개(+확률적으로 추가/저주)를 부여하고, 부여된 인첸트 이름 목록을 반환 */
    private List<Component> applyRandom(ItemStack item, int max) {
        List<Component> added = new ArrayList<>();
        double extraChance = plugin.getConfig().getDouble("enchanting.extra-enchant-chance", 0.10);
        double curseChance = plugin.getConfig().getDouble("enchanting.curse-chance", 0.01);

        if (!addOne(item, false, added)) {
            return added;
        }
        while (item.getEnchantments().size() < max && random.nextDouble() < extraChance) {
            if (!addOne(item, false, added)) {
                break;
            }
        }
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
        item.addUnsafeEnchantment(en, level); // 적용 가능 여부와 상관없이 부여
        added.add(en.displayName(level));
        return true;
    }

    /** 게임에 존재하는 모든 인첸트 (검에 적용 가능한지, 서로 충돌하는지는 따지지 않음) */
    private List<Enchantment> candidates(ItemStack item, boolean curse) {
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
            list.add(en);
        }
        return list;
    }
}
