package com.alpha6000.simpleteleport.effect;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/** Odd ones: shrinking away, a music box, fireworks, hearts and a screaming goat. */
final class FunTheme {
    private FunTheme() {
    }

    /** The smallest the player gets before vanishing, as a share of their size. */
    private static final double SMALLEST = 0.15;
    /** Ticks to grow back after arriving. */
    private static final int GROW_TICKS = 10;
    /** A rising C major arpeggio, as note block notes (0 = F#, 24 = the top). */
    private static final float[] ARPEGGIO = {pitch(6), pitch(10), pitch(13), pitch(18), pitch(22)};
    private static final Color[] FIREWORK_COLORS = {
            Color.fromRGB(255, 80, 80), Color.fromRGB(255, 200, 60), Color.fromRGB(90, 220, 255),
            Color.fromRGB(150, 255, 120), Color.fromRGB(230, 120, 255)};

    static List<WarpEffect> all() {
        return List.of(musicBoxSound(), fireworkSound(), goatSound(),
                shrinkWarp(), noteWarp(), fireworkWarp(),
                fireworkDestination(), heartDestination());
    }

    /** The sound pitch of a note block note. */
    private static float pitch(int note) {
        return (float) Math.pow(2, (note - 12) / 12.0);
    }

    // ---- Shrinking

    private static NamespacedKey shrinkKey() {
        return new NamespacedKey(JavaPlugin.getProvidingPlugin(FunTheme.class), "warp_shrink");
    }

    /** Scales the player to a share of their size; 1 removes the change. Not saved with the player. */
    private static void setScale(Player player, double scale) {
        AttributeInstance attribute = player.getAttribute(Attribute.SCALE);
        if (attribute == null) {
            return;
        }
        NamespacedKey key = shrinkKey();
        attribute.removeModifier(key);
        if (scale < 0.999) {
            attribute.addTransientModifier(new AttributeModifier(key, scale - 1, AttributeModifier.Operation.MULTIPLY_SCALAR_1));
        }
    }

    /** On disable: nobody may stay small. */
    static void resetAll() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            setScale(player, 1);
        }
    }

    private static WarpEffect shrinkWarp() {
        return new WarpEffect("shrink_warp", EffectCategory.WARP, "縮んで消える", Material.POISONOUS_POTATO,
                "体がどんどん小さくなって消え、ワープ先で元に戻る") {
            @Override
            public void tick(Player player, Location destination, int elapsed, int total) {
                double progress = (double) elapsed / total;
                setScale(player, 1 - (1 - SMALLEST) * progress * progress);
                if (elapsed % 4 == 0) {
                    player.getWorld().spawnParticle(Particle.WHITE_ASH, player.getLocation().add(0, 0.5, 0), 4, 0.4, 0.4, 0.4, 0);
                }
            }

            @Override
            public void end(Player player) {
                setScale(player, 1);
            }

            @Override
            public void departure(Player player, Location from) {
                from.getWorld().spawnParticle(Particle.POOF, from.clone().add(0, 0.2, 0), 8, 0.1, 0.1, 0.1, 0.02);
            }

            @Override
            public void arrival(Player player, Location at) {
                // Arrive tiny and grow back over half a second.
                setScale(player, SMALLEST);
                for (int step = 1; step <= GROW_TICKS; step++) {
                    double u = (double) step / GROW_TICKS;
                    Fx.later(step, () -> {
                        if (player.isOnline()) {
                            setScale(player, SMALLEST + (1 - SMALLEST) * (1 - (1 - u) * (1 - u)));
                        }
                    });
                }
                at.getWorld().spawnParticle(Particle.POOF, at.clone().add(0, 0.2, 0), 8, 0.1, 0.1, 0.1, 0.02);
            }
        };
    }

    // ---- Music box

    private static WarpEffect musicBoxSound() {
        return new WarpEffect("musicbox_sound", EffectCategory.SOUND, "オルゴール", Material.JUKEBOX,
                "ベルの音で和音を上っていき、和音で到着") {
            @Override
            public void tick(Player player, Location destination, int elapsed, int total) {
                // The arpeggio is spread over the countdown, so it always ends on the top note.
                int spacing = Math.max(2, total / (ARPEGGIO.length + 1));
                if (elapsed % spacing == 0) {
                    int note = elapsed / spacing - 1;
                    if (note >= 0 && note < ARPEGGIO.length) {
                        player.getWorld().playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, SoundCategory.PLAYERS,
                                0.8f, ARPEGGIO[note]);
                    }
                }
            }

            @Override
            public void departure(Player player, Location from) {
                from.getWorld().playSound(from, Sound.BLOCK_NOTE_BLOCK_CHIME, SoundCategory.PLAYERS, 0.8f, pitch(18));
            }

            @Override
            public void arrival(Player player, Location at) {
                World world = at.getWorld();
                for (int note : new int[]{6, 10, 13}) {
                    world.playSound(at, Sound.BLOCK_NOTE_BLOCK_BELL, SoundCategory.PLAYERS, 0.7f, pitch(note));
                }
            }
        };
    }

    private static WarpEffect noteWarp() {
        return new WarpEffect("note_warp", EffectCategory.WARP, "音符", Material.NOTE_BLOCK,
                "色とりどりの音符がまわりを回る") {
            @Override
            public void tick(Player player, Location destination, int elapsed, int total) {
                if (elapsed % 3 != 0) {
                    return;
                }
                Location feet = player.getLocation();
                double a = elapsed * 0.3;
                // For NOTE, a count of 0 makes the first offset the colour (0 to 1 around the wheel).
                feet.getWorld().spawnParticle(Particle.NOTE, feet.getX() + Math.cos(a) * 1.1, feet.getY() + 1.2 + Math.sin(a * 0.5) * 0.5,
                        feet.getZ() + Math.sin(a) * 1.1, 0, (elapsed % 24) / 24.0, 0, 0, 1);
            }

            @Override
            public void departure(Player player, Location from) {
                from.getWorld().spawnParticle(Particle.NOTE, from.clone().add(0, 1.2, 0), 12, 0.6, 0.6, 0.6, 1);
            }
        };
    }

    // ---- Fireworks (particles only, so nobody is hurt)

    private static WarpEffect fireworkSound() {
        return new WarpEffect("firework_sound", EffectCategory.SOUND, "花火の音", Material.FIREWORK_ROCKET,
                "ヒューッと打ち上がり、ドーンと開いてパチパチ") {
            @Override
            public void departure(Player player, Location from) {
                from.getWorld().playSound(from, Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, SoundCategory.PLAYERS, 1f, 1f);
            }

            @Override
            public void arrival(Player player, Location at) {
                World world = at.getWorld();
                world.playSound(at, Sound.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, SoundCategory.PLAYERS, 1f, 1f);
                Fx.later(8, () -> world.playSound(at, Sound.ENTITY_FIREWORK_ROCKET_TWINKLE, SoundCategory.PLAYERS, 1f, 1f));
            }
        };
    }

    private static WarpEffect fireworkWarp() {
        return new WarpEffect("firework_warp", EffectCategory.WARP, "打ち上げ", Material.GUNPOWDER,
                "火花がらせんを描いて上り、空へ打ち上がる") {
            @Override
            public void tick(Player player, Location destination, int elapsed, int total) {
                Location feet = player.getLocation();
                double a = elapsed * 0.4;
                double y = (elapsed % 15) / 15.0 * 2.4;
                Fx.dot(feet.getWorld(), Particle.FIREWORK, feet.getX() + Math.cos(a) * 0.9, feet.getY() + y,
                        feet.getZ() + Math.sin(a) * 0.9, null);
            }

            @Override
            public void departure(Player player, Location from) {
                World world = from.getWorld();
                ThreadLocalRandom random = Fx.random();
                for (int i = 0; i < 20; i++) {
                    Fx.shoot(world, Particle.FIREWORK, from.getX(), from.getY() + 0.5, from.getZ(),
                            random.nextDouble(-0.1, 0.1), 1, random.nextDouble(-0.1, 0.1), 0.4 + random.nextDouble(0.4));
                }
            }
        };
    }

    private static WarpEffect fireworkDestination() {
        return new WarpEffect("firework_destination", EffectCategory.DESTINATION, "大輪の花火", Material.FIREWORK_STAR,
                "到着した真上で色とりどりの花火が開く") {
            @Override
            public void tick(Player player, Location destination, int elapsed, int total) {
                if (Fx.loaded(destination) && elapsed % 5 == 0) {
                    destination.getWorld().spawnParticle(Particle.FIREWORK, destination.clone().add(0, 0.2, 0), 2, 0.3, 0, 0.3, 0.02);
                }
            }

            @Override
            public void arrival(Player player, Location at) {
                World world = at.getWorld();
                ThreadLocalRandom random = Fx.random();
                Location centre = at.clone().add(0, 4, 0);
                Particle.DustOptions colour = new Particle.DustOptions(FIREWORK_COLORS[random.nextInt(FIREWORK_COLORS.length)], 1.4f);
                // A sphere of coloured specks, opening outward over a few ticks.
                for (int step = 1; step <= 4; step++) {
                    double radius = step * 0.5;
                    Fx.later(step, () -> {
                        for (int i = 0; i < 40; i++) {
                            double u = random.nextDouble(-1, 1);
                            double t = random.nextDouble(Math.PI * 2);
                            double s = Math.sqrt(1 - u * u);
                            Fx.dot(world, Particle.DUST, centre.getX() + s * Math.cos(t) * radius,
                                    centre.getY() + u * radius, centre.getZ() + s * Math.sin(t) * radius, colour);
                        }
                    });
                }
                world.spawnParticle(Particle.FLASH, centre, 1, 0, 0, 0, 0, Color.WHITE);
                Fx.later(6, () -> world.spawnParticle(Particle.FIREWORK, centre, 30, 1.2, 1.2, 1.2, 0.05));
            }
        };
    }

    // ---- Hearts

    private static WarpEffect heartDestination() {
        return new WarpEffect("heart_destination", EffectCategory.DESTINATION, "ハート", Material.POPPY,
                "ワープ先にハートが浮かび、到着でハートがあふれる") {
            @Override
            public void tick(Player player, Location destination, int elapsed, int total) {
                if (Fx.loaded(destination) && elapsed % 6 == 0) {
                    destination.getWorld().spawnParticle(Particle.HEART, destination.clone().add(0, 1, 0), 1, 0.5, 0.4, 0.5, 0);
                }
            }

            @Override
            public void arrival(Player player, Location at) {
                World world = at.getWorld();
                // A heart shape drawn standing up behind the player, then a burst of hearts.
                for (int i = 0; i < 24; i++) {
                    double t = i * (Math.PI * 2 / 24);
                    double x = 16 * Math.pow(Math.sin(t), 3) / 16 * 0.8;
                    double y = (13 * Math.cos(t) - 5 * Math.cos(2 * t) - 2 * Math.cos(3 * t) - Math.cos(4 * t)) / 16 * 0.8;
                    Fx.dot(world, Particle.HEART, at.getX() + x, at.getY() + 1.6 + y, at.getZ(), null);
                }
                world.spawnParticle(Particle.HEART, at.clone().add(0, 1, 0), 8, 0.6, 0.5, 0.6, 0);
            }
        };
    }

    // ---- Goat

    private static WarpEffect goatSound() {
        return new WarpEffect("goat_sound", EffectCategory.SOUND, "ヤギの叫び", Material.GOAT_HORN,
                "叫ぶヤギ。それだけ") {
            @Override
            public void start(Player player) {
                player.getWorld().playSound(player.getLocation(), Sound.ENTITY_GOAT_SCREAMING_AMBIENT, SoundCategory.PLAYERS, 1f, 1f);
            }

            @Override
            public void departure(Player player, Location from) {
                from.getWorld().playSound(from, Sound.ENTITY_GOAT_SCREAMING_LONG_JUMP, SoundCategory.PLAYERS, 1f, 1f);
            }

            @Override
            public void arrival(Player player, Location at) {
                at.getWorld().playSound(at, Sound.ENTITY_GOAT_SCREAMING_AMBIENT, SoundCategory.PLAYERS, 1f, 1.3f);
            }
        };
    }
}
