package kr.enchantupgrade;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** 강화 단계 저장, 확률 계산, 로어 표시 */
public final class UpgradeManager {

    public enum Result { SUCCESS, FAILURE, DOWNGRADE, DESTROY }

    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();
    private static final String LORE_PREFIX = "강화 +";

    private final EnchantUpgradePlugin plugin;
    private final Random random = new Random();

    public UpgradeManager(EnchantUpgradePlugin plugin) {
        this.plugin = plugin;
    }

    private FileConfiguration cfg() {
        return plugin.getConfig();
    }

    public int maxLevel() {
        return cfg().getInt("upgrade.max-level", 10);
    }

    public double bonus(String key, double def) {
        return cfg().getDouble("upgrade.bonuses." + key, def);
    }

    // ------------------------------------------------------------
    // 강화 가능 장비 판별
    // ------------------------------------------------------------
    public static boolean isUpgradable(Material m) {
        String n = m.name();
        return n.endsWith("_SWORD") || n.endsWith("_AXE") || n.endsWith("_PICKAXE")
                || n.endsWith("_SHOVEL") || n.endsWith("_HOE")
                || n.endsWith("_HELMET") || n.endsWith("_CHESTPLATE")
                || n.endsWith("_LEGGINGS") || n.endsWith("_BOOTS")
                || m == Material.BOW || m == Material.CROSSBOW || m == Material.SHIELD;
    }

    public static boolean isTool(Material m) {
        String n = m.name();
        return n.endsWith("_AXE") || n.endsWith("_PICKAXE") || n.endsWith("_SHOVEL") || n.endsWith("_HOE");
    }

    // ------------------------------------------------------------
    // 강화 단계
    // ------------------------------------------------------------
    public static int getLevel(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return 0;
        }
        Integer v = item.getItemMeta().getPersistentDataContainer().get(Items.LEVEL_KEY, PersistentDataType.INTEGER);
        return v == null ? 0 : v;
    }

    public static void setLevel(ItemStack item, int level) {
        ItemMeta meta = item.getItemMeta();
        if (level <= 0) {
            meta.getPersistentDataContainer().remove(Items.LEVEL_KEY);
        } else {
            meta.getPersistentDataContainer().set(Items.LEVEL_KEY, PersistentDataType.INTEGER, level);
        }
        List<Component> lore = stripLore(meta.lore());
        if (level > 0) {
            lore.add(Items.text(LORE_PREFIX + level, NamedTextColor.GOLD));
        }
        meta.lore(lore.isEmpty() ? null : lore);
        item.setItemMeta(meta);
    }

    private static List<Component> stripLore(List<Component> lore) {
        List<Component> out = new ArrayList<>();
        if (lore != null) {
            for (Component c : lore) {
                if (!PLAIN.serialize(c).startsWith(LORE_PREFIX)) {
                    out.add(c);
                }
            }
        }
        return out;
    }

    // ------------------------------------------------------------
    // 확률
    // ------------------------------------------------------------
    /** {성공, 실패, 하락, 파괴} */
    public double[] chances(int level) {
        String base = "upgrade.level-settings." + level + ".";
        if (!cfg().contains(base + "success")) {
            return new double[]{0.5, 0.5, 0.0, 0.0};
        }
        return new double[]{
                cfg().getDouble(base + "success"),
                cfg().getDouble(base + "failure"),
                cfg().getDouble(base + "downgrade"),
                cfg().getDouble(base + "destroy")
        };
    }

    public Result roll(int level) {
        double[] c = chances(level);
        double r = random.nextDouble();
        if (r < c[0]) {
            return Result.SUCCESS;
        }
        r -= c[0];
        if (r < c[1]) {
            return Result.FAILURE;
        }
        r -= c[1];
        if (r < c[2]) {
            return Result.DOWNGRADE;
        }
        return Result.DESTROY;
    }

    private static String pct(double v) {
        return String.format("%.0f%%", v * 100.0);
    }

    /** 모루 결과칸에 보여줄 미리보기 아이템 (실제 지급 아이템이 아님) */
    public ItemStack createPreview(ItemStack first, int level) {
        ItemStack preview = first.clone();
        setLevel(preview, level + 1);
        ItemMeta meta = preview.getItemMeta();
        List<Component> lore = meta.lore() == null ? new ArrayList<>() : new ArrayList<>(meta.lore());
        if (cfg().getBoolean("upgrade.show-success-chance", true)) {
            double[] c = chances(level);
            lore.add(Component.empty());
            lore.add(Items.text("[강화 확률]", NamedTextColor.YELLOW));
            lore.add(Items.text("성공 " + pct(c[0]) + " / 실패 " + pct(c[1]), NamedTextColor.GRAY));
            if (c[2] > 0 || c[3] > 0) {
                lore.add(Items.text("하락 " + pct(c[2]) + " / 파괴 " + pct(c[3]), NamedTextColor.RED));
            }
        }
        meta.lore(lore);
        meta.getPersistentDataContainer().set(Items.PREVIEW_KEY, PersistentDataType.BYTE, (byte) 1);
        preview.setItemMeta(meta);
        return preview;
    }
}
