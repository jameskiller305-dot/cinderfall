package me.cinderfall;

import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.concurrent.ThreadLocalRandom;

/** 15 accelerating strikes, a pause, then the fireball. */
final class SolarTempest extends BukkitRunnable {

    // Ticks to wait before each strike.
    private static final int[] DELAYS = {12, 11, 10, 9, 8, 7, 6, 6, 5, 4, 4, 3, 3, 2, 2};
    private static final int PAUSE = 25;

    private final CinderfallPlugin plugin;
    private final Player caster;
    private final World world;
    private final Location target;
    private int strikes;
    private int wait = DELAYS[0];

    SolarTempest(CinderfallPlugin plugin, Player caster) {
        this.plugin = plugin;
        this.caster = caster;
        this.world = caster.getWorld();
        this.target = findTarget(caster, plugin.getConfig().getDouble("ability.range", 50));
    }

    void start() {
        runTaskTimer(plugin, 1L, 1L);
    }

    private static Location findTarget(Player player, double range) {
        Location eye = player.getEyeLocation();
        Vector dir = eye.getDirection();
        World world = player.getWorld();
        RayTraceResult hit = world.rayTrace(eye, dir, range, FluidCollisionMode.NEVER, true, 0.5,
                e -> e instanceof LivingEntity && !e.equals(player));
        if (hit != null) {
            if (hit.getHitEntity() != null) return hit.getHitEntity().getLocation();
            return hit.getHitPosition().toLocation(world);
        }
        // Aimed at open sky: drop the target to the ground below.
        Location end = eye.clone().add(dir.multiply(range));
        RayTraceResult down = world.rayTraceBlocks(end, new Vector(0, -1, 0), 128);
        return down != null ? down.getHitPosition().toLocation(world) : end;
    }

    private boolean casterGone() {
        return !caster.isOnline() || caster.isDead() || !caster.getWorld().equals(world);
    }

    @Override
    public void run() {
        if (casterGone()) {
            cancel();
            return;
        }
        if (strikes == DELAYS.length) {
            Effects.charge(caster.getEyeLocation().add(caster.getLocation().getDirection()));
        }
        if (--wait > 0) return;

        if (strikes < DELAYS.length) {
            strike();
            strikes++;
            if (strikes < DELAYS.length) {
                wait = DELAYS[strikes];
            } else {
                wait = PAUSE;
                world.playSound(caster.getLocation(), Sound.BLOCK_BEACON_POWER_SELECT, 2f, 0.6f);
            }
        } else {
            cancel();
            launchFireball();
        }
    }

    private void strike() {
        FileConfiguration config = plugin.getConfig();
        double radius = config.getDouble("ability.strike-radius", 2.5);
        double damage = config.getDouble("ability.strike-damage", 4.0);
        ThreadLocalRandom random = ThreadLocalRandom.current();

        Location loc = target.clone().add(random.nextDouble(-radius, radius), 0,
                random.nextDouble(-radius, radius));
        // Visual bolt only, so no fires or destroyed loot. Damage is applied below.
        world.strikeLightningEffect(loc);
        Effects.strike(loc);
        for (LivingEntity victim : loc.getNearbyLivingEntities(radius)) {
            if (!victim.equals(caster)) victim.damage(damage, caster);
        }
    }

    private void launchFireball() {
        double range = plugin.getConfig().getDouble("ability.range", 50);
        Location start = caster.getEyeLocation().add(caster.getEyeLocation().getDirection().multiply(1.5));
        Vector toTarget = target.clone().add(0, 0.5, 0).toVector().subtract(start.toVector());
        Vector dir = toTarget.lengthSquared() < 0.01
                ? caster.getEyeLocation().getDirection() : toTarget.normalize();
        Vector step = dir.clone().multiply(1.1);

        // Don't start the fireball inside or behind a wall.
        if (world.rayTraceBlocks(caster.getEyeLocation(), caster.getEyeLocation().getDirection(), 1.5,
                FluidCollisionMode.NEVER, true) != null) {
            start = caster.getEyeLocation();
        }
        start.setYaw(0);
        start.setPitch(0);

        ItemDisplay ball = world.spawn(start, ItemDisplay.class, d -> {
            d.setItemStack(new ItemStack(Material.FIRE_CHARGE));
            d.setBillboard(Display.Billboard.CENTER);
            d.setBrightness(new Display.Brightness(15, 15));
            d.setTransformation(new Transformation(new Vector3f(), new Quaternionf(),
                    new Vector3f(2f, 2f, 2f), new Quaternionf()));
            d.setTeleportDuration(1);
            d.setPersistent(false);
        });
        world.playSound(start, Sound.ENTITY_BLAZE_SHOOT, 2f, 0.5f);

        Location pos = start.clone();
        new BukkitRunnable() {
            double travelled;
            int age;

            @Override
            public void run() {
                if (casterGone() || !ball.isValid()) {
                    ball.remove();
                    cancel();
                    return;
                }
                RayTraceResult hit = world.rayTrace(pos, dir, step.length(), FluidCollisionMode.NEVER,
                        true, 0.6, e -> e instanceof LivingEntity && !e.equals(caster));
                if (hit != null) {
                    explode(hit.getHitPosition().toLocation(world).subtract(dir.clone().multiply(0.3)));
                    return;
                }
                pos.add(step);
                travelled += step.length();
                ball.teleport(pos);
                Effects.fireball(pos, dir, age++);
                if (travelled >= range + 5) explode(pos);
            }

            private void explode(Location at) {
                ball.remove();
                cancel();
                FileConfiguration config = plugin.getConfig();
                // Passing the caster as the source keeps the blast from hurting them.
                world.createExplosion(at, (float) config.getDouble("ability.explosion-power", 6.0),
                        false, config.getBoolean("ability.explosion-breaks-blocks", false), caster);
                Effects.explosion(plugin, at);
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }
}
