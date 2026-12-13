package me.cinderfall;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.util.concurrent.ThreadLocalRandom;

final class Effects {

    private static final Particle.DustOptions BLUE =
            new Particle.DustOptions(Color.fromRGB(40, 140, 255), 1.1f);

    private Effects() {
    }

    /** White flash, blue sparks, ground arcs and a trail down the strike. */
    static void strike(Location loc) {
        World w = loc.getWorld();
        Location base = loc.clone().add(0, 0.3, 0);
        w.spawnParticle(Particle.FLASH, base, 1, 0, 0, 0, 0, Color.WHITE);
        w.spawnParticle(Particle.ELECTRIC_SPARK, base, 30, 0.4, 0.4, 0.4, 0.6);
        for (int i = 0; i < 4; i++) {
            arc(base, randomDirection(0.3), 2.0);
        }
        for (double y = 0; y < 8; y += 0.5) {
            w.spawnParticle(Particle.DUST, base.clone().add(0, y, 0), 2, 0.2, 0.1, 0.2, 0, BLUE);
        }
    }

    static void charge(Location loc) {
        World w = loc.getWorld();
        w.spawnParticle(Particle.ELECTRIC_SPARK, loc, 6, 0.3, 0.3, 0.3, 0.2);
        w.spawnParticle(Particle.SMALL_FLAME, loc, 4, 0.2, 0.2, 0.2, 0.02);
    }

    static void fireball(Location loc, Vector dir, int age) {
        World w = loc.getWorld();
        w.spawnParticle(Particle.FLAME, loc, 16, 0.3, 0.3, 0.3, 0.03);
        w.spawnParticle(Particle.DUST, loc, 6, 0.4, 0.4, 0.4, 0,
                new Particle.DustOptions(Color.ORANGE, 1.6f));
        w.spawnParticle(Particle.DUST, loc, 4, 0.3, 0.3, 0.3, 0,
                new Particle.DustOptions(Color.YELLOW, 1.4f));
        w.spawnParticle(Particle.WAX_ON, loc.clone().subtract(dir), 6, 0.3, 0.3, 0.3, 0.5);
        w.spawnParticle(Particle.SMOKE, loc.clone().subtract(dir), 4, 0.2, 0.2, 0.2, 0.01);

        // Two blue arcs spiralling around the flight path.
        Vector side = dir.getCrossProduct(new Vector(0, 1, 0));
        if (side.lengthSquared() < 0.001) side = new Vector(1, 0, 0);
        side.normalize();
        Vector up = side.getCrossProduct(dir).normalize();
        for (int i = 0; i < 2; i++) {
            for (int s = 0; s < 4; s++) {
                double angle = (age + s / 4.0) * 0.9 + i * Math.PI;
                Vector offset = side.clone().multiply(Math.cos(angle))
                        .add(up.clone().multiply(Math.sin(angle)))
                        .add(dir.clone().multiply(s * 0.28));
                w.spawnParticle(Particle.DUST, loc.clone().add(offset), 1, 0, 0, 0, 0, BLUE);
            }
        }
    }

    static void explosion(Plugin plugin, Location loc) {
        World w = loc.getWorld();
        w.playSound(loc, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 3f, 0.8f);
        w.playSound(loc, Sound.ENTITY_GENERIC_EXPLODE, 3f, 0.6f);
        w.spawnParticle(Particle.FLASH, loc, 3, 0.2, 0.2, 0.2, 0, Color.WHITE);
        w.spawnParticle(Particle.EXPLOSION_EMITTER, loc, 2, 0.5, 0.5, 0.5, 0);
        w.spawnParticle(Particle.FLAME, loc, 250, 0.5, 0.5, 0.5, 0.35);
        w.spawnParticle(Particle.DUST, loc, 100, 2, 1.5, 2, 0,
                new Particle.DustOptions(Color.ORANGE, 2.5f));
        w.spawnParticle(Particle.DUST, loc, 60, 1.5, 1.2, 1.5, 0,
                new Particle.DustOptions(Color.YELLOW, 2f));
        w.spawnParticle(Particle.LARGE_SMOKE, loc, 60, 1.5, 1, 1.5, 0.05);
        for (int i = 0; i < 10; i++) {
            arc(loc, randomDirection(0), 6.0);
        }

        new BukkitRunnable() {
            int tick;

            @Override
            public void run() {
                tick++;
                if (tick <= 10) {
                    // Shockwave ring expanding outward.
                    double radius = tick * 0.8;
                    for (int i = 0; i < 48; i++) {
                        double a = Math.PI * 2 * i / 48;
                        Location p = loc.clone().add(Math.cos(a) * radius, 0.3, Math.sin(a) * radius);
                        w.spawnParticle(Particle.FLAME, p, 1, 0, 0, 0, 0);
                        w.spawnParticle(Particle.SMOKE, p, 1, 0, 0, 0, 0);
                    }
                }
                // Lingering embers and smoke.
                w.spawnParticle(Particle.LAVA, loc, 3, 2, 0.3, 2, 0);
                w.spawnParticle(Particle.SMALL_FLAME, loc, 8, 2.5, 0.5, 2.5, 0.01);
                w.spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, loc, 1, 1.5, 0.3, 1.5, 0.01);
                if (tick >= 40) cancel();
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    /** A jagged blue line. */
    private static void arc(Location from, Vector dir, double length) {
        World w = from.getWorld();
        ThreadLocalRandom r = ThreadLocalRandom.current();
        Location p = from.clone();
        for (double d = 0; d < length; d += 0.25) {
            p.add(dir.clone().multiply(0.25));
            p.add(r.nextDouble(-0.15, 0.15), r.nextDouble(-0.15, 0.15), r.nextDouble(-0.15, 0.15));
            w.spawnParticle(Particle.DUST, p, 1, 0, 0, 0, 0, BLUE);
        }
    }

    private static Vector randomDirection(double maxY) {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        double a = r.nextDouble(Math.PI * 2);
        double y = maxY > 0 ? r.nextDouble(0, maxY) : r.nextDouble(-0.3, 0.8);
        return new Vector(Math.cos(a), y, Math.sin(a)).normalize();
    }
}
