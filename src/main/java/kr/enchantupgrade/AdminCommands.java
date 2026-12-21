package kr.enchantupgrade;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.Map;

/** /인첸트 [수량] -> 인첸트 북, /강화 [수량] -> 강화석 (관리자 전용) */
public final class AdminCommands implements CommandExecutor {

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("플레이어만 사용할 수 있습니다.", NamedTextColor.RED));
            return true;
        }
        if (!player.hasPermission("enchantupgrade.admin")) {
            player.sendMessage(Component.text("권한이 없습니다.", NamedTextColor.RED));
            return true;
        }

        int amount = 1;
        if (args.length >= 1) {
            try {
                amount = Integer.parseInt(args[0]);
            } catch (NumberFormatException e) {
                player.sendMessage(Component.text("수량은 숫자로 입력해주세요.", NamedTextColor.RED));
                return true;
            }
        }
        if (amount < 1 || amount > 64) {
            player.sendMessage(Component.text("수량은 1~64 사이로 입력해주세요.", NamedTextColor.RED));
            return true;
        }

        boolean book = command.getName().equals("인첸트");
        ItemStack item = book ? Items.createBook(amount) : Items.createStone(amount);
        Map<Integer, ItemStack> left = player.getInventory().addItem(item);
        for (ItemStack rest : left.values()) {
            player.getWorld().dropItem(player.getLocation(), rest);
        }
        player.sendMessage(Component.text((book ? "인첸트 북 " : "강화석 ") + amount + "개를 받았습니다.", NamedTextColor.GREEN));
        return true;
    }
}
