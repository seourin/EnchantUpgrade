package kr.enchantupgrade;

import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.FishHook;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Trident;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerItemDamageEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

import java.util.Random;

/** 투구 보호, 활/쇠뇌 추가 피해, 삼지창 추가 투사체, 낚싯대 속도, 내구성 보너스, 커스텀 아이템 제작 차단 */
public final class BonusListener implements Listener {

    private final EnchantUpgradePlugin plugin;
    private final Random random = new Random();
    /** 추가 삼지창을 소환하는 동안 이벤트 재귀를 막는 플래그 */
    private boolean spawningExtra = false;

    public BonusListener(EnchantUpgradePlugin plugin) {
        this.plugin = plugin;
    }

    /** 투구: 화염 / 폭발 / 원거리 피해 감소 (강화 단계에 따라 각각 +1씩 순환) */
    @EventHandler(ignoreCancelled = true)
    public void onDamaged(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player player)) {
            return;
        }
        int level = UpgradeManager.getLevel(player.getInventory().getHelmet());
        if (level <= 0) {
            return;
        }
        UpgradeManager up = plugin.upgrades();
        int[] prot = up.helmetProtection(level);
        double per = up.helmetReductionPerLevel();

        double reduction = 0.0;
        EntityDamageEvent.DamageCause cause = e.getCause();
        switch (cause) {
            case FIRE, FIRE_TICK, LAVA, HOT_FLOOR -> reduction += prot[0] * per;
            case BLOCK_EXPLOSION, ENTITY_EXPLOSION -> reduction += prot[1] * per;
            case PROJECTILE -> reduction += prot[2] * per;
            default -> { }
        }
        if (cause != EntityDamageEvent.DamageCause.PROJECTILE
                && e instanceof EntityDamageByEntityEvent byEntity && byEntity.getDamager() instanceof Projectile) {
            reduction += prot[2] * per;
        }
        if (reduction <= 0) {
            return;
        }
        reduction = Math.min(0.8, reduction);
        e.setDamage(e.getDamage() * (1.0 - reduction));
    }

    /** 활: 대상 현재 체력 비례 추가 피해, 쇠뇌: 고정 추가 피해 */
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
            e.setDamage(e.getDamage() + victim.getHealth() * up.bowPercent(level) / 100.0);
        } else if (weapon.getType() == Material.CROSSBOW) {
            e.setDamage(e.getDamage() + up.crossbowDamage(level));
        }
    }

    /** 삼지창: 던질 때 강화 단계만큼 추가 삼지창(회수 불가)을 부채꼴로 함께 발사 */
    @EventHandler(ignoreCancelled = true)
    public void onTridentLaunch(ProjectileLaunchEvent e) {
        if (spawningExtra) {
            return;
        }
        if (!(e.getEntity() instanceof Trident trident) || !(trident.getShooter() instanceof Player player)) {
            return;
        }
        ItemStack item = trident.getItemStack();
        int level = UpgradeManager.getLevel(item);
        if (level <= 0) {
            return;
        }
        int extra = plugin.upgrades().tridentExtra(level);
        if (extra <= 0) {
            return;
        }
        double spread = plugin.getConfig().getDouble("upgrade.bonuses.trident-spread-degrees", 5.0);

        // 추가 삼지창은 충성(귀환)과 줍기를 제거해서 바닥에 쌓이거나 무한 귀환하지 않게 한다.
        ItemStack copy = item.clone();
        copy.removeEnchantment(Enchantment.LOYALTY);

        Vector base = trident.getVelocity();
        spawningExtra = true;
        try {
            for (int i = 1; i <= extra; i++) {
                double angle = Math.toRadians(((i + 1) / 2) * spread * (i % 2 == 1 ? 1 : -1));
                Vector v = base.clone().rotateAroundY(angle);
                trident.getWorld().spawn(trident.getLocation(), Trident.class, t -> {
                    t.setShooter(player);
                    t.setItemStack(copy);
                    t.setVelocity(v);
                    t.setDamage(trident.getDamage());
                    t.setCritical(trident.isCritical());
                    t.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
                });
            }
        } finally {
            spawningExtra = false;
        }
    }

    /** 낚싯대: 찌를 던질 때 입질 대기 시간을 줄여 낚시 속도 증가 */
    @EventHandler
    public void onFish(PlayerFishEvent e) {
        if (e.getState() != PlayerFishEvent.State.FISHING) {
            return;
        }
        Player p = e.getPlayer();
        ItemStack rod = p.getInventory().getItemInMainHand();
        if (rod.getType() != Material.FISHING_ROD) {
            rod = p.getInventory().getItemInOffHand();
        }
        if (rod.getType() != Material.FISHING_ROD) {
            return;
        }
        int level = UpgradeManager.getLevel(rod);
        if (level <= 0) {
            return;
        }
        double factor = 1.0 + plugin.upgrades().fishingSpeed(level);
        FishHook hook = e.getHook();
        int min = Math.max(1, (int) (hook.getMinWaitTime() / factor));
        int max = Math.max(min, (int) (hook.getMaxWaitTime() / factor));
        hook.setMinWaitTime(min);
        hook.setMaxWaitTime(max);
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
        double u;
        if (UpgradeManager.isTool(item.getType())) {
            u = up.toolUnbreaking(level);
        } else if (item.getType() == Material.SHIELD) {
            u = up.shieldUnbreaking(level);
        } else {
            return;
        }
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
