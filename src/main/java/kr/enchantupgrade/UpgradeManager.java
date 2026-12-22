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
import java.util.Locale;
import java.util.Random;

/** 강화 단계 저장, 확률/비용 계산, 강화 능력치 계산 및 로어 표시 */
public final class UpgradeManager {

    public enum Result { SUCCESS, FAILURE, DOWNGRADE, DESTROY }

    /** 강화 가능한 장비 종류 */
    public enum Kind { SWORD, BOW, CROSSBOW, TRIDENT, HELMET, CHESTPLATE, LEGGINGS, BOOTS, SHIELD, TOOL, FISHING_ROD }

    /** 표시용 능력치 한 줄 (이름, 값) */
    public record Stat(String label, String value) { }

    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();
    private static final String LORE_PREFIX = "강화 +";
    private static final String STAT_PREFIX = "▸ ";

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
    public static Kind kindOf(Material m) {
        String n = m.name();
        if (n.endsWith("_SWORD")) return Kind.SWORD;
        if (n.endsWith("_AXE") || n.endsWith("_PICKAXE") || n.endsWith("_SHOVEL") || n.endsWith("_HOE")) return Kind.TOOL;
        if (n.endsWith("_HELMET")) return Kind.HELMET;
        if (n.endsWith("_CHESTPLATE")) return Kind.CHESTPLATE;
        if (n.endsWith("_LEGGINGS")) return Kind.LEGGINGS;
        if (n.endsWith("_BOOTS")) return Kind.BOOTS;
        return switch (m) {
            case BOW -> Kind.BOW;
            case CROSSBOW -> Kind.CROSSBOW;
            case TRIDENT -> Kind.TRIDENT;
            case SHIELD -> Kind.SHIELD;
            case FISHING_ROD -> Kind.FISHING_ROD;
            default -> null;
        };
    }

    public static boolean isUpgradable(Material m) {
        return kindOf(m) != null;
    }

    public static boolean isTool(Material m) {
        return kindOf(m) == Kind.TOOL;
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

    /** 강화 단계를 저장하고 로어(강화 단계 + 현재 능력치)를 갱신한다. */
    public void setLevel(ItemStack item, int level) {
        ItemMeta meta = item.getItemMeta();
        if (level <= 0) {
            meta.getPersistentDataContainer().remove(Items.LEVEL_KEY);
        } else {
            meta.getPersistentDataContainer().set(Items.LEVEL_KEY, PersistentDataType.INTEGER, level);
        }
        List<Component> lore = stripLore(meta.lore());
        if (level > 0) {
            lore.add(Items.text(LORE_PREFIX + level, NamedTextColor.GOLD));
            for (Stat s : stats(item.getType(), level)) {
                lore.add(Items.text(STAT_PREFIX + s.label() + " ", NamedTextColor.GRAY)
                        .append(Items.text(s.value(), NamedTextColor.GREEN)));
            }
        }
        meta.lore(lore.isEmpty() ? null : lore);
        item.setItemMeta(meta);
    }

    private static List<Component> stripLore(List<Component> lore) {
        List<Component> out = new ArrayList<>();
        if (lore != null) {
            for (Component c : lore) {
                String s = PLAIN.serialize(c);
                if (!s.startsWith(LORE_PREFIX) && !s.startsWith(STAT_PREFIX)) {
                    out.add(c);
                }
            }
        }
        return out;
    }

    // ------------------------------------------------------------
    // 능력치 계산 (효과 적용과 로어 표시가 같은 값을 쓰도록 여기서 일괄 계산)
    // ------------------------------------------------------------
    /** 검: 공격 속도 */
    public double attackSpeedBonus(int level) {
        return bonus("sword-attack-speed-per-level", 0.3) * level;
    }

    /** 활: 대상 현재 체력 비례 추가 피해 (%) */
    public double bowPercent(int level) {
        return Math.min(bonus("bow-current-health-damage-max-percent", 15.0),
                bonus("bow-current-health-damage-percent-per-level", 1.5) * level);
    }

    /** 쇠뇌: 추가 고정 피해 */
    public double crossbowDamage(int level) {
        return bonus("crossbow-damage-per-level", 0.5) * level;
    }

    /** 삼지창: 추가 투사체 개수 */
    public int tridentExtra(int level) {
        return (int) Math.floor(bonus("trident-extra-projectiles-per-level", 1.0) * level + 1.0E-9);
    }

    /**
     * 투구: {화염, 폭발, 원거리} 보호 레벨.
     * 1강마다 화염 -> 폭발 -> 원거리 순서로 +1, 최대 강화 시에는 셋 모두 +1 추가.
     */
    public int[] helmetProtection(int level) {
        boolean full = level >= maxLevel();
        int n = full ? level - 1 : level;
        int[] p = {(n + 2) / 3, (n + 1) / 3, n / 3};
        if (full) {
            p[0]++;
            p[1]++;
            p[2]++;
        }
        return p;
    }

    /** 보호 1레벨당 피해 감소 비율 */
    public double helmetReductionPerLevel() {
        return bonus("helmet-reduction-per-level", 0.08);
    }

    /** 갑옷/바지: 최대 체력(HP) 증가량 (하트 한 칸 = 2.0) */
    public double healthBonus(Kind kind, int level) {
        String key = kind == Kind.CHESTPLATE ? "chestplate-health-per-level" : "leggings-health-per-level";
        return bonus(key, 2.0) * level;
    }

    /** 신발: 이동 속도 증가 비율 */
    public double speedBonus(int level) {
        return bonus("boots-speed-multiplier-per-level", 0.05) * level;
    }

    /** 방패: 내구성 레벨 */
    public double shieldUnbreaking(int level) {
        return bonus("shield-unbreaking-per-level", 1.0) * level;
    }

    /** 곡괭이/도끼/삽/괭이: 홀수 강화에 내구성 +1 */
    public int toolUnbreaking(int level) {
        return (level + 1) / 2;
    }

    /** 곡괭이/도끼/삽/괭이: 짝수 강화에 효율 +1 */
    public int toolEfficiency(int level) {
        return level / 2;
    }

    /** 효율 레벨 e 의 채굴 속도 보너스 (바닐라: e*e+1) */
    public double miningBonus(int level) {
        int e = toolEfficiency(level);
        return e > 0 ? e * e + 1.0 : 0.0;
    }

    /** 낚싯대: 낚시찌 입질 속도 증가 비율 (0.5 = +50%) */
    public double fishingSpeed(int level) {
        return bonus("fishing-speed-per-level", 0.5) * level;
    }

    private static String fmt(double v) {
        String s = String.format(Locale.ROOT, "%.2f", v);
        if (s.contains(".")) {
            s = s.replaceAll("0+$", "").replaceAll("\\.$", "");
        }
        return s;
    }

    /** 해당 장비가 주어진 강화 단계에서 가지는 능력치 목록 */
    public List<Stat> stats(Material type, int level) {
        List<Stat> out = new ArrayList<>();
        Kind kind = kindOf(type);
        if (kind == null) {
            return out;
        }
        switch (kind) {
            case SWORD -> out.add(new Stat("공격 속도", "+" + fmt(attackSpeedBonus(level))));
            case BOW -> out.add(new Stat("현재 체력 비례 데미지", "+" + fmt(bowPercent(level)) + "%"));
            case CROSSBOW -> out.add(new Stat("추가 고정 데미지", "+" + fmt(crossbowDamage(level))));
            case TRIDENT -> out.add(new Stat("추가 투사체", "+" + tridentExtra(level)));
            case HELMET -> {
                int[] p = helmetProtection(level);
                out.add(new Stat("화염 보호", "+" + p[0]));
                out.add(new Stat("폭발 보호", "+" + p[1]));
                out.add(new Stat("원거리 보호", "+" + p[2]));
            }
            case CHESTPLATE, LEGGINGS -> out.add(new Stat("최대 체력", "+" + fmt(healthBonus(kind, level) / 2.0) + "칸"));
            case BOOTS -> out.add(new Stat("이동 속도", "+" + fmt(speedBonus(level) * 100.0) + "%"));
            case SHIELD -> out.add(new Stat("내구성", "+" + fmt(shieldUnbreaking(level))));
            case TOOL -> {
                out.add(new Stat("내구성", "+" + toolUnbreaking(level)));
                out.add(new Stat("효율", "+" + toolEfficiency(level)));
            }
            case FISHING_ROD -> out.add(new Stat("낚시찌 속도", "+" + fmt(fishingSpeed(level) * 100.0) + "%"));
        }
        return out;
    }

    /** "능력치 +현재 → +다음" 형태의 변화 표시 줄 */
    public List<Component> changeLines(Material type, int from, int to) {
        List<Component> out = new ArrayList<>();
        List<Stat> a = stats(type, from);
        List<Stat> b = stats(type, to);
        for (int i = 0; i < b.size(); i++) {
            String before = i < a.size() ? a.get(i).value() : "+0";
            out.add(Items.text(STAT_PREFIX + b.get(i).label() + " ", NamedTextColor.GRAY)
                    .append(Items.text(before, NamedTextColor.GRAY))
                    .append(Items.text(" → ", NamedTextColor.DARK_GRAY))
                    .append(Items.text(b.get(i).value(), NamedTextColor.GREEN)));
        }
        return out;
    }

    // ------------------------------------------------------------
    // 강화석 비용
    // ------------------------------------------------------------
    /** 현재 단계(level)에서 다음 단계로 강화 시도할 때 필요한 강화석 개수 */
    public int stoneCost(int level) {
        String path = "upgrade.level-settings." + level + ".stones";
        if (cfg().contains(path)) {
            return Math.max(1, cfg().getInt(path));
        }
        return 1 + level / 2;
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
    public ItemStack createPreview(ItemStack first, int level, int stoneAmount) {
        ItemStack preview = first.clone();
        setLevel(preview, level + 1);
        ItemMeta meta = preview.getItemMeta();
        List<Component> lore = meta.lore() == null ? new ArrayList<>() : new ArrayList<>(meta.lore());

        lore.add(Component.empty());
        lore.add(Items.text("[강화 능력치 변화]", NamedTextColor.YELLOW));
        lore.addAll(changeLines(first.getType(), level, level + 1));

        int cost = stoneCost(level);
        lore.add(Component.empty());
        lore.add(Items.text("필요 강화석: " + cost + "개 (보유 " + stoneAmount + "개)",
                stoneAmount >= cost ? NamedTextColor.AQUA : NamedTextColor.RED));
        if (stoneAmount < cost) {
            lore.add(Items.text("강화석이 부족합니다!", NamedTextColor.RED));
        }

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
