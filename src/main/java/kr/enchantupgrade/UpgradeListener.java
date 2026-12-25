package kr.enchantupgrade;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.inventory.AnvilInventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;

/**
 * 모루 왼쪽 칸에 장비, 오른쪽 칸에 강화석을 넣으면 결과칸에 강화 미리보기가 나타나고,
 * 결과를 꺼내면 확률에 따라 성공/실패/하락/파괴가 결정된다.
 * 필요한 강화석 개수는 강화 단계가 오를수록 늘어난다. 강화 후 장비는 모루 칸에 그대로 남는다.
 */
public final class UpgradeListener implements Listener {

    private final EnchantUpgradePlugin plugin;
    private final UpgradeManager up;

    public UpgradeListener(EnchantUpgradePlugin plugin, UpgradeManager up) {
        this.plugin = plugin;
        this.up = up;
    }

    @EventHandler
    public void onPrepare(PrepareAnvilEvent e) {
        AnvilInventory inv = e.getInventory();
        ItemStack first = inv.getItem(0);
        ItemStack second = inv.getItem(1);
        if (second == null) {
            return;
        }
        // 인첸트 북은 모루에서 사용 불가
        if (Items.isBook(second)) {
            e.setResult(null);
            return;
        }
        if (!Items.isStone(second)) {
            // 아이템 합치기: 인첸트가 된 아이템끼리는 합칠 수 없고, 아이템 + 인첸트 북(바닐라)은 가능
            if (first != null && plugin.getConfig().getBoolean("anvil.block-enchanted-merge", true)) {
                boolean bookIntoItem = second.getType() == Material.ENCHANTED_BOOK
                        && first.getType() != Material.ENCHANTED_BOOK;
                if (!bookIntoItem && hasEnchants(first) && hasEnchants(second)) {
                    e.setResult(null);
                    if (e.getView().getPlayer() instanceof Player p) {
                        p.sendActionBar(Component.text("인첸트가 된 아이템끼리는 합칠 수 없습니다. (인첸트 북은 가능)",
                                NamedTextColor.RED));
                    }
                }
            }
            return;
        }
        if (first == null || !UpgradeManager.isUpgradable(first.getType())) {
            e.setResult(null);
            return;
        }
        int level = UpgradeManager.getLevel(first);
        if (level >= up.maxLevel()) {
            e.setResult(null);
            return;
        }
        e.setResult(up.createPreview(first, level, second.getAmount()));
        e.getView().setRepairCost(1);
    }

    /** 인첸트가 붙어 있거나(장비) 저장된 인첸트가 있는(인첸트 북) 아이템인지 */
    private static boolean hasEnchants(ItemStack item) {
        if (item == null || item.getType().isAir()) {
            return false;
        }
        if (!item.getEnchantments().isEmpty()) {
            return true;
        }
        return item.getItemMeta() instanceof EnchantmentStorageMeta esm && esm.hasStoredEnchants();
    }

    @EventHandler
    public void onResultClick(InventoryClickEvent e) {
        if (!(e.getInventory() instanceof AnvilInventory inv)) {
            return;
        }
        if (e.getRawSlot() != 2) {
            return;
        }
        if (!Items.isPreview(e.getCurrentItem())) {
            return;
        }
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player player)) {
            return;
        }

        ItemStack first = inv.getItem(0);
        ItemStack second = inv.getItem(1);
        if (first == null || !Items.isStone(second)) {
            return;
        }
        int level = UpgradeManager.getLevel(first);
        if (level >= up.maxLevel()) {
            return;
        }

        int cost = up.stoneCost(level);
        if (second.getAmount() < cost) {
            player.sendMessage(Component.text("강화석이 부족합니다. (필요 " + cost + "개 / 보유 " + second.getAmount() + "개)",
                    NamedTextColor.RED));
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1.0f, 1.0f);
            return;
        }

        UpgradeManager.Result result = up.roll(level);

        // 재료 소모: 필요한 개수만큼 강화석 소모, 장비는 결과에 따라 모루 칸에 그대로 남긴다
        ItemStack stone = second.clone();
        stone.setAmount(stone.getAmount() - cost);
        inv.setItem(0, null);
        inv.setItem(1, stone.getAmount() <= 0 ? null : stone);
        inv.setItem(2, null);

        ItemStack out = null;
        switch (result) {
            case SUCCESS -> {
                out = first.clone();
                up.setLevel(out, level + 1);
                player.sendMessage(Component.text("강화 성공! +" + level + " -> +" + (level + 1), NamedTextColor.GREEN));
                up.changeLines(out.getType(), level, level + 1).forEach(player::sendMessage);
                player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1.0f, 1.0f);
            }
            case FAILURE -> {
                out = first.clone();
                player.sendMessage(Component.text("강화 실패... 강화 단계는 그대로입니다. (+" + level + ")", NamedTextColor.YELLOW));
                player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1.0f, 1.0f);
            }
            case DOWNGRADE -> {
                out = first.clone();
                int down = Math.max(0, level - 1);
                up.setLevel(out, down);
                player.sendMessage(Component.text("강화 실패! 단계가 하락했습니다. +" + level + " -> +" + down, NamedTextColor.RED));
                up.changeLines(out.getType(), level, down).forEach(player::sendMessage);
                player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1.0f, 0.7f);
            }
            case DESTROY -> {
                player.sendMessage(Component.text("강화 실패! 장비가 파괴되었습니다.", NamedTextColor.DARK_RED));
                player.playSound(player.getLocation(), Sound.ENTITY_ITEM_BREAK, 1.0f, 1.0f);
            }
        }

        // 결과 아이템을 인벤토리로 보내지 않고 모루의 장비 칸(왼쪽)에 다시 넣어 연속 강화할 수 있게 한다.
        if (out != null) {
            inv.setItem(0, out);
        }
        player.updateInventory();
        plugin.getServer().getScheduler().runTask(plugin, player::updateInventory);
    }
}
