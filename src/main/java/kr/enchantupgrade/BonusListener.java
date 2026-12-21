package kr.enchantupgrade;

import org.bukkit.Material;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerItemDamageEvent;
import org.bukkit.inventory.ItemStack;

import java.util.Random;

/** 투구 보호, 활/석궁 추가 피해, 내구도 보너스, 커스텀 아이템 제작 차단 */
public final class BonusListener implements Listener {

    private final EnchantUpgradePlugin plugin;
    private final Random random = new Random();

    public BonusListener(EnchantUpgradePlugin plugin) {
        this.plugin = plugin;
    }

    /** 투구: 화염 / 투사체 / 폭발 피해 감소 */
    @EventHandler(ignoreCancelled = true)
    public void onDamaged(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player player)) {
            return;
        }
        int level = UpgradeManager.getLevel(player.getInventory().getHelmet());
        if (level <= 0) {
            return;
        }
        EntityDamageEvent.DamageCause cause = e.getCause();
        boolean match = cause == EntityDamageEvent.DamageCause.FIRE
                || cause == EntityDamageEvent.DamageCause.FIRE_TICK
                || cause == EntityDamageEvent.DamageCause.PROJECTILE
                || cause == EntityDamageEvent.DamageCause.BLOCK_EXPLOSION
                || cause == EntityDamageEvent.DamageCause.ENTITY_EXPLOSION;
        if (!match && e instanceof EntityDamageByEntityEvent byEntity && byEntity.getDamager() instanceof Projectile) {
            match = true;
        }
        if (!match) {
            return;
        }
        // 보호 인첸트 1레벨 = 피해 8% 감소 기준
        double levels = plugin.upgrades().bonus("helmet-protection-levels-per-level", 0.4) * level;
        double reduction = Math.min(0.8, 0.08 * levels);
        e.setDamage(e.getDamage() * (1.0 - reduction));
    }

    /** 활: 대상 현재 체력 비례 추가 피해, 석궁: 고정 추가 피해 */
    @EventHandler(ignoreCancelled = true)
    public void onArrowHit(EntityDamageByEntityEvent e) {
        if (!(e.getDamager() instanceof AbstractArrow arrow)) {
            return;
        }
        if (!(arrow.getShooter() instanceof Player)) {
            return;
        }
        if (!(e.getEntity() instanceof LivingEntity victim)) {
            return;
        }
        ItemStack weapon = arrow.getWeapon();
        int level = UpgradeManager.getLevel(weapon);
        if (level <= 0) {
            return;
        }
        UpgradeManager up = plugin.upgrades();
        if (weapon.getType() == Material.BOW) {
            double pct = Math.min(
                    up.bonus("bow-current-health-damage-max-percent", 15.0),
                    up.bonus("bow-current-health-damage-percent-per-level", 1.5) * level);
            e.setDamage(e.getDamage() + victim.getHealth() * pct / 100.0);
        } else if (weapon.getType() == Material.CROSSBOW) {
            e.setDamage(e.getDamage() + up.bonus("crossbow-damage-per-level", 0.5) * level);
        }
    }

    /** 곡괭이/삽/도끼/괭이/방패: 내구도 감소 확률 감소 (내구성 인첸트 환산) */
    @EventHandler(ignoreCancelled = true)
    public void onItemDamage(PlayerItemDamageEvent e) {
        ItemStack item = e.getItem();
        int level = UpgradeManager.getLevel(item);
        if (level <= 0) {
            return;
        }
        UpgradeManager up = plugin.upgrades();
        double per;
        if (UpgradeManager.isTool(item.getType())) {
            per = up.bonus("tool-unbreaking-per-level", 0.5);
        } else if (item.getType() == Material.SHIELD) {
            per = up.bonus("shield-unbreaking-per-level", 1.0);
        } else {
            return;
        }
        double u = per * level;
        double cancelChance = u / (u + 1.0);
        if (random.nextDouble() < cancelChance) {
            e.setCancelled(true);
        }
    }

    /** 강화석/인첸트 북은 제작 재료로 쓸 수 없음 */
    @EventHandler
    public void onCraft(PrepareItemCraftEvent e) {
        for (ItemStack i : e.getInventory().getMatrix()) {
            if (Items.isCustom(i)) {
                e.getInventory().setResult(null);
                return;
            }
        }
    }
}
