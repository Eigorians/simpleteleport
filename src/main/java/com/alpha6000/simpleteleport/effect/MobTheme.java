package com.alpha6000.simpleteleport.effect;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/** Mobs: the warden, the skeleton and the enderman. */
final class MobTheme {
    private MobTheme() {
    }

    private static final ItemStack BONE = new ItemStack(Material.BONE);
    private static final ItemStack ARROW = new ItemStack(Material.ARROW);
    private static final ItemStack PEARL = new ItemStack(Material.ENDER_PEARL);
    private static final ItemStack EYE = new ItemStack(Material.ENDER_EYE);
    private static final Particle.DustOptions VOID = new Particle.DustOptions(Color.fromRGB(15, 10, 25), 1.4f);
    private static final Particle.DustOptions SCULK = new Particle.DustOptions(Color.fromRGB(20, 90, 110), 1.1f);

    static List<WarpEffect> all() {
        return List.of(wardenSound(), wardenWarp(), wardenDestination(),
                skeletonSound(), skeletonWarp(), skeletonDestination(),
                endermanSound(), endermanWarp(), endermanDestination());
    }

    // ---- Warden

    private static WarpEffect wardenSound() {
        return new WarpEffect("warden_sound", EffectCategory.SOUND, "ワーデンの咆哮", Material.SCULK_SHRIEKER,
                "触角がカチカチ鳴り、ソニックブームで飛ぶ") {
            @Override
            public void start(Player player) {
                player.getWorld().playSound(player.getLocation(), Sound.ENTITY_WARDEN_SONIC_CHARGE, SoundCategory.PLAYERS, 0.8f, 1f);
            }

            @Override
            public void tick(Player player, Location destination, int elapsed, int total) {
                if (elapsed % 12 == 0) {
                    player.getWorld().playSound(player.getLocation(), Sound.ENTITY_WARDEN_TENDRIL_CLICKS,
                            SoundCategory.PLAYERS, 1f, 1f);
                }
            }

            @Override
            public void end(Player player) {
                Fx.stopNearby(player, Sound.ENTITY_WARDEN_SONIC_CHARGE);
            }

            @Override
            public void departure(Player player, Location from) {
                from.getWorld().playSound(from, Sound.ENTITY_WARDEN_SONIC_BOOM, SoundCategory.PLAYERS, 0.6f, 1f);
            }

            @Override
            public void arrival(Player player, Location at) {
                at.getWorld().playSound(at, Sound.ENTITY_WARDEN_ROAR, SoundCategory.PLAYERS, 0.5f, 1.1f);
            }
        };
    }

    private static WarpEffect wardenWarp() {
        return new WarpEffect("warden_warp", EffectCategory.WARP, "スカルクの魂", Material.SCULK,
                "足元にスカルクが広がり、魂が立ちのぼる") {
            @Override
            public void tick(Player player, Location destination, int elapsed, int total) {
                Location feet = player.getLocation();
                World world = feet.getWorld();
                double progress = (double) elapsed / total;
                if (elapsed % 2 == 0) {
                    // The sculk spreads out over the ground as the countdown runs.
                    world.spawnParticle(Particle.DUST, feet.clone().add(0, 0.05, 0), 3, 0.4 + progress, 0, 0.4 + progress, 0, SCULK);
                    world.spawnParticle(Particle.SCULK_CHARGE_POP, feet.clone().add(0, 0.1, 0), 1, 0.4 + progress, 0, 0.4 + progress, 0.01);
                }
                if (elapsed % 5 == 0) {
                    world.spawnParticle(Particle.SCULK_SOUL, feet.clone().add(0, 0.2, 0), 1, 0.6, 0.1, 0.6, 0.03);
                }
            }

            @Override
            public void departure(Player player, Location from) {
                World world = from.getWorld();
                world.spawnParticle(Particle.SONIC_BOOM, from.clone().add(0, 1, 0), 1, 0, 0, 0, 0);
                world.spawnParticle(Particle.SCULK_SOUL, from.clone().add(0, 0.5, 0), 12, 0.4, 0.5, 0.4, 0.05);
            }
        };
    }

    private static WarpEffect wardenDestination() {
        return new WarpEffect("warden_destination", EffectCategory.DESTINATION, "ソニックブーム", Material.ECHO_SHARD,
                "ワープ先で叫び声の輪が昇り、到着でソニックブームが落ちてくる") {
            @Override
            public void tick(Player player, Location destination, int elapsed, int total) {
                if (Fx.loaded(destination) && elapsed % 10 == 0) {
                    destination.getWorld().spawnParticle(Particle.SHRIEK, destination.clone().add(0, 0.2, 0), 1, 0, 0, 0, 0, 0);
                }
            }

            @Override
            public void arrival(Player player, Location at) {
                World world = at.getWorld();
                // A sonic boom coming down from the sky, one ring per tick.
                for (int step = 0; step < 6; step++) {
                    double y = 7.5 - step * 1.4;
                    Fx.later(step, () -> world.spawnParticle(Particle.SONIC_BOOM, at.clone().add(0, Math.max(0.6, y), 0),
                            1, 0, 0, 0, 0));
                }
                Fx.later(6, () -> world.spawnParticle(Particle.SCULK_SOUL, at.clone().add(0, 0.3, 0), 15, 0.5, 0.2, 0.5, 0.06));
            }
        };
    }

    // ---- Skeleton

    private static WarpEffect skeletonSound() {
        return new WarpEffect("skeleton_sound", EffectCategory.SOUND, "骨の音", Material.SKELETON_SKULL,
                "骨がカラカラ鳴り、弓の音で飛ぶ") {
            @Override
            public void tick(Player player, Location destination, int elapsed, int total) {
                if (elapsed % 7 == 0) {
                    player.getWorld().playSound(player.getLocation(), Sound.ENTITY_SKELETON_STEP, SoundCategory.PLAYERS,
                            0.8f, 0.8f + Fx.random().nextFloat() * 0.6f);
                }
                if (elapsed == total / 2) {
                    player.getWorld().playSound(player.getLocation(), Sound.ENTITY_SKELETON_AMBIENT, SoundCategory.PLAYERS, 1f, 1f);
                }
            }

            @Override
            public void departure(Player player, Location from) {
                from.getWorld().playSound(from, Sound.ENTITY_SKELETON_SHOOT, SoundCategory.PLAYERS, 1f, 0.9f);
            }

            @Override
            public void arrival(Player player, Location at) {
                at.getWorld().playSound(at, Sound.ENTITY_ARROW_HIT, SoundCategory.PLAYERS, 1f, 0.8f);
                at.getWorld().playSound(at, Sound.BLOCK_BONE_BLOCK_BREAK, SoundCategory.PLAYERS, 1f, 1f);
            }
        };
    }

    private static WarpEffect skeletonWarp() {
        return new WarpEffect("skeleton_warp", EffectCategory.WARP, "骨の渦", Material.BONE,
                "骨がぐるぐる回り、最後にバラバラに飛び散る") {
            @Override
            public void tick(Player player, Location destination, int elapsed, int total) {
                Location feet = player.getLocation();
                World world = feet.getWorld();
                double progress = (double) elapsed / total;
                for (int i = 0; i < 3; i++) {
                    double a = elapsed * (0.15 + progress * 0.25) + i * (Math.PI * 2 / 3);
                    double y = 0.8 + Math.sin(elapsed * 0.2 + i) * 0.4;
                    Fx.dot(world, Particle.ITEM, feet.getX() + Math.cos(a) * 1.1, feet.getY() + y,
                            feet.getZ() + Math.sin(a) * 1.1, BONE);
                }
            }

            @Override
            public void departure(Player player, Location from) {
                World world = from.getWorld();
                world.spawnParticle(Particle.ITEM, from.clone().add(0, 1, 0), 25, 0.3, 0.5, 0.3, 0.15, BONE);
                world.spawnParticle(Particle.POOF, from.clone().add(0, 1, 0), 10, 0.3, 0.5, 0.3, 0.02);
            }
        };
    }

    private static WarpEffect skeletonDestination() {
        return new WarpEffect("skeleton_destination", EffectCategory.DESTINATION, "矢の雨", Material.ARROW,
                "ワープ先に矢が降りそそぎ、到着で骨が散らばる") {
            @Override
            public void tick(Player player, Location destination, int elapsed, int total) {
                if (!Fx.loaded(destination) || elapsed % 3 != 0) {
                    return;
                }
                ThreadLocalRandom random = Fx.random();
                double a = random.nextDouble(Math.PI * 2);
                double r = random.nextDouble(1.2);
                destination.getWorld().spawnParticle(Particle.ITEM, destination.getX() + Math.cos(a) * r,
                        destination.getY() + 4, destination.getZ() + Math.sin(a) * r, 0, 0, -1, 0, 0.5, ARROW);
            }

            @Override
            public void arrival(Player player, Location at) {
                World world = at.getWorld();
                world.spawnParticle(Particle.CRIT, at.clone().add(0, 0.5, 0), 25, 0.4, 0.3, 0.4, 0.3);
                world.spawnParticle(Particle.ITEM, at.clone().add(0, 0.3, 0), 15, 0.5, 0.1, 0.5, 0.1, BONE);
            }
        };
    }

    // ---- Enderman

    private static WarpEffect endermanSound() {
        return new WarpEffect("enderman_sound", EffectCategory.SOUND, "エンダーマンの声", Material.ENDERMAN_SPAWN_EGG,
                "目が合った時の声がして、低いワープ音で消える") {
            @Override
            public void start(Player player) {
                player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ENDERMAN_STARE, SoundCategory.PLAYERS, 0.5f, 1f);
            }

            @Override
            public void tick(Player player, Location destination, int elapsed, int total) {
                if (elapsed % 20 == 10) {
                    player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ENDERMAN_AMBIENT, SoundCategory.PLAYERS, 0.7f, 0.9f);
                }
            }

            @Override
            public void end(Player player) {
                Fx.stopNearby(player, Sound.ENTITY_ENDERMAN_STARE);
            }

            @Override
            public void departure(Player player, Location from) {
                from.getWorld().playSound(from, Sound.ENTITY_ENDERMAN_TELEPORT, SoundCategory.PLAYERS, 1f, 0.6f);
            }

            @Override
            public void arrival(Player player, Location at) {
                at.getWorld().playSound(at, Sound.ENTITY_ENDERMAN_TELEPORT, SoundCategory.PLAYERS, 1f, 0.8f);
                at.getWorld().playSound(at, Sound.ENTITY_ENDERMAN_SCREAM, SoundCategory.PLAYERS, 0.3f, 1.2f);
            }
        };
    }

    private static WarpEffect endermanWarp() {
        return new WarpEffect("enderman_warp", EffectCategory.WARP, "エンダーの粒子", Material.ENDER_PEARL,
                "紫の粒がどんどん体に吸い込まれていく") {
            @Override
            public void tick(Player player, Location destination, int elapsed, int total) {
                Location body = player.getLocation().add(0, 1, 0);
                int count = 3 + (int) ((double) elapsed / total * 12);
                // Portal particles drift back to where they were spawned, so they look pulled in.
                body.getWorld().spawnParticle(Particle.PORTAL, body, count, 0.5, 0.9, 0.5, 1.2);
                if (elapsed % 4 == 0) {
                    body.getWorld().spawnParticle(Particle.DUST, body, 2, 0.3, 0.6, 0.3, 0, VOID);
                }
            }

            @Override
            public void departure(Player player, Location from) {
                World world = from.getWorld();
                world.spawnParticle(Particle.REVERSE_PORTAL, from.clone().add(0, 1, 0), 50, 0.3, 0.8, 0.3, 0.05);
                world.spawnParticle(Particle.ITEM, from.clone().add(0, 1, 0), 10, 0.2, 0.4, 0.2, 0.12, PEARL);
            }
        };
    }

    private static WarpEffect endermanDestination() {
        return new WarpEffect("enderman_destination", EffectCategory.DESTINATION, "エンドの門", Material.ENDER_EYE,
                "ワープ先に黒い穴が開き、エンダーアイが回る") {
            @Override
            public void tick(Player player, Location destination, int elapsed, int total) {
                if (!Fx.loaded(destination) || elapsed % 2 != 0) {
                    return;
                }
                World world = destination.getWorld();
                double radius = 0.3 + Math.min(1, (double) elapsed / total * 1.4) * 0.6;
                world.spawnParticle(Particle.DUST, destination.clone().add(0, 0.05, 0), 4, radius / 2, 0, radius / 2, 0, VOID);
                for (int i = 0; i < 4; i++) {
                    double a = elapsed * 0.12 + i * (Math.PI / 2);
                    Fx.dot(world, Particle.ITEM, destination.getX() + Math.cos(a) * (radius + 0.4), destination.getY() + 0.6,
                            destination.getZ() + Math.sin(a) * (radius + 0.4), EYE);
                }
            }

            @Override
            public void arrival(Player player, Location at) {
                World world = at.getWorld();
                world.spawnParticle(Particle.REVERSE_PORTAL, at.clone().add(0, 1, 0), 60, 0.2, 0.6, 0.2, 0.08);
                world.spawnParticle(Particle.WITCH, at.clone().add(0, 0.5, 0), 15, 0.5, 0.3, 0.5, 0.05);
            }
        };
    }
}
