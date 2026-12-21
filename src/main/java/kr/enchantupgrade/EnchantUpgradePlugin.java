package kr.enchantupgrade;

import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public final class EnchantUpgradePlugin extends JavaPlugin {

    private UpgradeManager upgrades;
    private BonusTask bonusTask;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        Items.init(this);
        upgrades = new UpgradeManager(this);

        getServer().getPluginManager().registerEvents(new EnchantListener(this), this);
        getServer().getPluginManager().registerEvents(new UpgradeListener(this, upgrades), this);
        getServer().getPluginManager().registerEvents(new BonusListener(this), this);

        bonusTask = new BonusTask(this);
        bonusTask.runTaskTimer(this, 20L, 10L);

        AdminCommands admin = new AdminCommands();
        for (String name : new String[]{"인첸트", "강화"}) {
            PluginCommand cmd = getCommand(name);
            if (cmd != null) {
                cmd.setExecutor(admin);
            }
        }
        getLogger().info("EnchantUpgrade enabled.");
    }

    @Override
    public void onDisable() {
        if (bonusTask != null) {
            bonusTask.cancel();
            bonusTask.cleanupAll();
        }
    }

    public UpgradeManager upgrades() {
        return upgrades;
    }
}
