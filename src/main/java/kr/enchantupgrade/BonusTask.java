package kr.enchantupgrade;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.scheduler.BukkitRunnable;

/** 장비 강화 단계에 따른 체력/이동속도/공격속도/채굴속도 보너스를 주기적으로 적용 */
public final class BonusTask extends BukkitRunnable {

    private final EnchantUpgradePlugin plugin;
    private final NamespacedKey healthKey;
    private final NamespacedKey speedKey;
    private final NamespacedKey attackSpeedKey;
    private final NamespacedKey miningKey;

    public BonusTask(EnchantUpgradePlugin plugin) {
        this.plugin = plugin;
        this.healthKey = new NamespacedKey(plugin, "bonus_health");
        this.speedKey = new NamespacedKey(plugin, "bonus_speed");
        this.attackSpeedKey = new NamespacedKey(plugin, "bonus_attack_speed");
        this.miningKey = new NamespacedKey(plugin, "bonus_mining");
    }

    @Override
    public void run() {
        UpgradeManager up = plugin.upgrades();
        for (Player p : Bukkit.getOnlinePlayers()) {
            PlayerInventory inv = p.getInventory();

            double health = up.bonus("chestplate-health-per-level", 2.0) * UpgradeManager.getLevel(inv.getChestplate())
                    + up.bonus("leggings-health-per-level", 2.0) * UpgradeManager.getLevel(inv.getLeggings());
            double speed = up.bonus("boots-speed-multiplier-per-level", 0.05) * UpgradeManager.getLevel(inv.getBoots());

            ItemStack hand = inv.getItemInMainHand();
            int handLevel = UpgradeManager.getLevel(hand);
            double attackSpeed = 0.0;
            double mining = 0.0;
            if (handLevel > 0) {
                Material type = hand.getType();
                if (type.name().endsWith("_SWORD")) {
                    attackSpeed = up.bonus("sword-attack-speed-per-level", 0.3) * handLevel;
                } else if (UpgradeManager.isTool(type)) {
                    // 효율 인첸트 환산: 레벨 e일 때 채굴 속도 보너스는 e*e+1
                    double e = up.bonus("tool-efficiency-per-level", 0.5) * handLevel;
                    mining = e * e + 1.0;
                }
            }

            apply(p.getAttribute(Attribute.MAX_HEALTH), healthKey, health, AttributeModifier.Operation.ADD_NUMBER);
            apply(p.getAttribute(Attribute.MOVEMENT_SPEED), speedKey, speed, AttributeModifier.Operation.ADD_SCALAR);
            apply(p.getAttribute(Attribute.ATTACK_SPEED), attackSpeedKey, attackSpeed, AttributeModifier.Operation.ADD_NUMBER);
            apply(p.getAttribute(Attribute.MINING_EFFICIENCY), miningKey, mining, AttributeModifier.Operation.ADD_NUMBER);
        }
    }

    private void apply(AttributeInstance inst, NamespacedKey key, double amount, AttributeModifier.Operation op) {
        if (inst == null) {
            return;
        }
        AttributeModifier existing = null;
        for (AttributeModifier m : inst.getModifiers()) {
            if (m.getKey().equals(key)) {
                existing = m;
                break;
            }
        }
        if (existing != null) {
            if (Math.abs(existing.getAmount() - amount) < 1.0E-9) {
                return;
            }
            inst.removeModifier(existing);
        }
        if (Math.abs(amount) > 1.0E-9) {
            inst.addTransientModifier(new AttributeModifier(key, amount, op));
        }
    }

    /** 플러그인 종료 시 적용했던 보너스 제거 */
    public void cleanupAll() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            apply(p.getAttribute(Attribute.MAX_HEALTH), healthKey, 0, AttributeModifier.Operation.ADD_NUMBER);
            apply(p.getAttribute(Attribute.MOVEMENT_SPEED), speedKey, 0, AttributeModifier.Operation.ADD_SCALAR);
            apply(p.getAttribute(Attribute.ATTACK_SPEED), attackSpeedKey, 0, AttributeModifier.Operation.ADD_NUMBER);
            apply(p.getAttribute(Attribute.MINING_EFFICIENCY), miningKey, 0, AttributeModifier.Operation.ADD_NUMBER);
        }
    }
}
