package me.cinderfall;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.LightningStrike;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class CinderfallPlugin extends JavaPlugin implements Listener {

    private NamespacedKey itemKey;
    private NamespacedKey boltKey;
    private NamespacedKey lightningKey;
    private final Map<UUID, Long> cooldowns = new HashMap<>();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        itemKey = new NamespacedKey(this, "crossbow");
        boltKey = new NamespacedKey(this, "bolt");
        lightningKey = new NamespacedKey(this, "lightning");
        getServer().getPluginManager().registerEvents(this, this);
    }

    private ItemStack createCrossbow() {
        ItemStack item = new ItemStack(Material.CROSSBOW);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(text("Cinderfall", NamedTextColor.GOLD).decorate(TextDecoration.BOLD));
        meta.lore(List.of(
                text("Passive: Stormbound", NamedTextColor.AQUA),
                text("Bolts call lightning on players.", NamedTextColor.GRAY),
                text("Ability: Solar Tempest", NamedTextColor.YELLOW),
                text("Sneak + left-click", NamedTextColor.GRAY)));
        meta.addEnchant(Enchantment.FLAME, 1, true);
        meta.getPersistentDataContainer().set(itemKey, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        return item;
    }

    private static Component text(String s, NamedTextColor color) {
        return Component.text(s, color).decoration(TextDecoration.ITALIC, false);
    }

    private boolean isCinderfall(ItemStack item) {
        return item != null && item.hasItemMeta()
                && item.getItemMeta().getPersistentDataContainer().has(itemKey, PersistentDataType.BYTE);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0 || !args[0].equalsIgnoreCase("give")) return false;
        Player target = args.length > 1 ? Bukkit.getPlayerExact(args[1])
                : sender instanceof Player p ? p : null;
        if (target == null) {
            sender.sendMessage("Player not found. Use /cinderfall give <player>");
            return true;
        }
        target.getInventory().addItem(createCrossbow())
                .values().forEach(left -> target.getWorld().dropItem(target.getLocation(), left));
        sender.sendMessage("Gave Cinderfall to " + target.getName());
        return true;
    }

    // ----- Passive: Stormbound -----

    @EventHandler(ignoreCancelled = true)
    public void onShoot(EntityShootBowEvent event) {
        if (!isCinderfall(event.getBow())) return;
        if (event.getProjectile() instanceof AbstractArrow arrow) {
            arrow.getPersistentDataContainer().set(boltKey, PersistentDataType.BYTE, (byte) 1);
            arrow.setFireTicks(2000);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBoltHit(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof AbstractArrow arrow)) return;
        if (!arrow.getPersistentDataContainer().has(boltKey, PersistentDataType.BYTE)) return;
        if (!(event.getEntity() instanceof Player victim) || victim.equals(arrow.getShooter())) return;

        // Wait out the hit invulnerability, otherwise the lightning does no damage.
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (!victim.isOnline() || victim.isDead()) return;
            Location loc = victim.getLocation();
            LightningStrike strike = loc.getWorld().strikeLightning(loc);
            strike.getPersistentDataContainer().set(lightningKey, PersistentDataType.BYTE, (byte) 1);
            Effects.strike(loc);
        }, 11L);
    }

    /** Stops our lightning from leaving fires behind. */
    @EventHandler(ignoreCancelled = true)
    public void onIgnite(BlockIgniteEvent event) {
        if (event.getIgnitingEntity() instanceof LightningStrike strike
                && strike.getPersistentDataContainer().has(lightningKey, PersistentDataType.BYTE)) {
            event.setCancelled(true);
        }
    }

    // ----- Ability: Solar Tempest -----

    @EventHandler
    public void onSwing(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        Action action = event.getAction();
        if (action != Action.LEFT_CLICK_AIR && action != Action.LEFT_CLICK_BLOCK) return;
        Player player = event.getPlayer();
        if (!player.isSneaking() || !isCinderfall(event.getItem())) return;
        event.setCancelled(true);

        long now = System.currentTimeMillis();
        long ready = cooldowns.getOrDefault(player.getUniqueId(), 0L);
        if (now < ready) {
            long seconds = (ready - now + 999) / 1000;
            player.sendActionBar(text("Solar Tempest: " + seconds + "s", NamedTextColor.RED));
            return;
        }
        cooldowns.put(player.getUniqueId(), now + getConfig().getLong("ability.cooldown-seconds", 30) * 1000L);

        player.sendActionBar(text("Solar Tempest!", NamedTextColor.GOLD));
        player.getWorld().playSound(player.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 1f, 1.6f);
        new SolarTempest(this, player).start();
    }
}
