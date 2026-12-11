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

/** Silly ones: burps, sneezes, chickens, drum rolls, raining food and a spotlight for the star. */
final class SillyTheme {
    private SillyTheme() {
    }

    private static final Material[] FOODS = {
            Material.BREAD, Material.COOKIE, Material.APPLE, Material.CAKE, Material.PUMPKIN_PIE,
            Material.COOKED_CHICKEN, Material.MELON_SLICE, Material.GOLDEN_CARROT};
    private static final Color[] CONFETTI = {
            Color.fromRGB(255, 70, 70), Color.fromRGB(255, 210, 50), Color.fromRGB(70, 200, 255),
            Color.fromRGB(110, 240, 110), Color.fromRGB(255, 120, 220), Color.WHITE};

    static List<WarpEffect> all() {
        return List.of(burpSound(), sneezeSound(), chickenSound(), boingSound(), drumRollSound(), catChoirSound(), villagerSound(),
                featherWarp(), sweatWarp(), angryWarp(), foodWarp(), slimeWarp(),
                spotlightDestination(), confettiDestination(), eggDestination(), slimeDestination());
    }

    private static void play(Location at, Sound sound, float volume, float pitch) {
        at.getWorld().playSound(at, sound, SoundCategory.PLAYERS, volume, pitch);
    }

    // ---- Sounds

    private static WarpEffect burpSound() {
        return new WarpEffect("burp_sound", EffectCategory.SOUND, "ゲップ", Material.ROTTEN_FLESH,
                "出発で「ゲフッ」、到着でもう一回「ゲェップ」") {
            @Override
            public void departure(Player player, Location from) {
                play(from, Sound.ENTITY_PLAYER_BURP, 1f, 1.2f);
            }

            @Override
            public void arrival(Player player, Location at) {
                play(at, Sound.ENTITY_PLAYER_BURP, 1f, 0.6f);
            }
        };
    }

    private static WarpEffect sneezeSound() {
        return new WarpEffect("sneeze_sound", EffectCategory.SOUND, "くしゃみ", Material.BAMBOO,
                "ハ…ハ…ハックション！の勢いで飛んでいく") {
            @Override
            public void tick(Player player, Location destination, int elapsed, int total) {
                // Building up to it: a few "ha... ha..." before the warp.
                if (elapsed % 20 == 10) {
                    play(player.getLocation(), Sound.ENTITY_PANDA_PRE_SNEEZE, 0.9f, 0.9f + 0.1f * (elapsed / 20));
                }
            }

            @Override
            public void departure(Player player, Location from) {
                play(from, Sound.ENTITY_PANDA_SNEEZE, 1f, 1f);
                from.getWorld().spawnParticle(Particle.SNEEZE, from.clone().add(0, 1.5, 0), 25, 0.3, 0.2, 0.3, 0.05);
            }
        };
    }

    private static WarpEffect chickenSound() {
        return new WarpEffect("chicken_sound", EffectCategory.SOUND, "ニワトリ大合唱", Material.EGG,
                "待っている間コッコッコッと鳴きっぱなし、到着でタマゴを産む") {
            @Override
            public void tick(Player player, Location destination, int elapsed, int total) {
                if (elapsed % 6 == 0) {
                    play(player.getLocation(), Sound.ENTITY_CHICKEN_AMBIENT, 0.7f, Fx.random().nextFloat(0.8f, 1.6f));
                }
            }

            @Override
            public void arrival(Player player, Location at) {
                play(at, Sound.ENTITY_CHICKEN_EGG, 1f, 1f);
                play(at, Sound.ENTITY_CHICKEN_HURT, 1f, 1.4f);
            }
        };
    }

    private static WarpEffect boingSound() {
        return new WarpEffect("boing_sound", EffectCategory.SOUND, "ボヨヨーン", Material.SLIME_BALL,
                "ボヨン、ボヨン…と跳ねて、ボヨヨーンと着地") {
            @Override
            public void tick(Player player, Location destination, int elapsed, int total) {
                if (elapsed % 10 == 0) {
                    play(player.getLocation(), Sound.ENTITY_SLIME_JUMP, 0.8f, 0.6f + 1.2f * elapsed / total);
                }
            }

            @Override
            public void arrival(Player player, Location at) {
                play(at, Sound.BLOCK_SLIME_BLOCK_FALL, 1f, 0.5f);
                for (int i = 1; i <= 3; i++) {
                    float pitch = 0.6f + i * 0.3f;
                    Fx.later(i * 4L, () -> play(at, Sound.ENTITY_SLIME_SQUISH, 0.8f, pitch));
                }
            }
        };
    }

    private static WarpEffect drumRollSound() {
        return new WarpEffect("drumroll_sound", EffectCategory.SOUND, "ドラムロール", Material.NOTE_BLOCK,
                "ドゥルルルル…ジャーン！") {
            @Override
            public void tick(Player player, Location destination, int elapsed, int total) {
                // Faster and louder towards the end.
                int gap = elapsed > total * 2 / 3 ? 1 : 2;
                if (elapsed % gap == 0) {
                    play(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_SNARE, 0.4f + 0.5f * elapsed / total, 1f);
                }
            }

            @Override
            public void arrival(Player player, Location at) {
                play(at, Sound.BLOCK_NOTE_BLOCK_BASEDRUM, 1f, 0.7f);
                play(at, Sound.BLOCK_NOTE_BLOCK_HAT, 1f, 0.6f);
                play(at, Sound.BLOCK_NOTE_BLOCK_BELL, 1f, 1f);
                play(at, Sound.BLOCK_NOTE_BLOCK_BELL, 1f, 1.26f);
                play(at, Sound.BLOCK_NOTE_BLOCK_BELL, 1f, 1.5f);
            }
        };
    }

    private static WarpEffect catChoirSound() {
        return new WarpEffect("cat_sound", EffectCategory.SOUND, "ネコの合唱", Material.STRING,
                "ニャー（ド）ニャー（ミ）ニャー（ソ）ニャー！") {
            private final float[] notes = {0.75f, 0.94f, 1.12f, 1.5f};

            @Override
            public void tick(Player player, Location destination, int elapsed, int total) {
                int spacing = Math.max(4, total / (notes.length + 1));
                int note = elapsed / spacing - 1;
                if (elapsed % spacing == 0 && note >= 0 && note < notes.length) {
                    play(player.getLocation(), Sound.ENTITY_CAT_AMBIENT, 0.9f, notes[note]);
                }
            }

            @Override
            public void arrival(Player player, Location at) {
                play(at, Sound.ENTITY_CAT_PURREOW, 1f, 1f);
            }
        };
    }

    private static WarpEffect villagerSound() {
        return new WarpEffect("villager_sound", EffectCategory.SOUND, "村人", Material.EMERALD,
                "「ハァン？」「フンッ」「ハァーン！」") {
            @Override
            public void start(Player player) {
                play(player.getLocation(), Sound.ENTITY_VILLAGER_AMBIENT, 1f, 1f);
            }

            @Override
            public void departure(Player player, Location from) {
                play(from, Sound.ENTITY_VILLAGER_NO, 1f, 1f);
            }

            @Override
            public void arrival(Player player, Location at) {
                play(at, Sound.ENTITY_VILLAGER_YES, 1f, 1f);
                Fx.later(8, () -> play(at, Sound.ENTITY_VILLAGER_CELEBRATE, 1f, 1.1f));
            }
        };
    }

    // ---- Around the player while waiting

    private static WarpEffect featherWarp() {
        ItemStack feather = new ItemStack(Material.FEATHER);
        return new WarpEffect("feather_warp", EffectCategory.WARP, "羽まみれ", Material.FEATHER,
                "羽が舞い散り続け、最後にタマゴが割れる") {
            @Override
            public void tick(Player player, Location destination, int elapsed, int total) {
                if (elapsed % 2 == 0) {
                    player.getWorld().spawnParticle(Particle.ITEM, player.getLocation().add(0, 1, 0), 2, 0.5, 0.6, 0.5, 0.05, feather);
                }
            }

            @Override
            public void departure(Player player, Location from) {
                from.getWorld().spawnParticle(Particle.EGG_CRACK, from.clone().add(0, 1, 0), 20, 0.4, 0.5, 0.4, 0.1);
                from.getWorld().spawnParticle(Particle.ITEM, from.clone().add(0, 1, 0), 25, 0.4, 0.5, 0.4, 0.15, feather);
            }
        };
    }

    private static WarpEffect sweatWarp() {
        return new WarpEffect("sweat_warp", EffectCategory.WARP, "汗だく", Material.WATER_BUCKET,
                "焦りすぎて頭から汗が噴き出す") {
            @Override
            public void tick(Player player, Location destination, int elapsed, int total) {
                Location head = player.getLocation().add(0, 2.1, 0);
                World world = head.getWorld();
                ThreadLocalRandom random = Fx.random();
                // More sweat the closer the warp gets.
                int drops = 1 + elapsed * 3 / total;
                for (int i = 0; i < drops; i++) {
                    Fx.dot(world, Particle.FALLING_WATER, head.getX() + random.nextDouble(-0.4, 0.4), head.getY(),
                            head.getZ() + random.nextDouble(-0.4, 0.4), null);
                }
                if (elapsed % 5 == 0) {
                    world.spawnParticle(Particle.SPLASH, head, 6, 0.3, 0.1, 0.3, 0);
                }
            }
        };
    }

    private static WarpEffect angryWarp() {
        return new WarpEffect("angry_warp", EffectCategory.WARP, "イライラ", Material.MAGMA_CREAM,
                "待ちきれず頭の上に怒りマークがポンポン出る") {
            @Override
            public void tick(Player player, Location destination, int elapsed, int total) {
                if (elapsed % 4 == 0) {
                    player.getWorld().spawnParticle(Particle.ANGRY_VILLAGER, player.getLocation().add(0, 2.2, 0), 1, 0.4, 0.2, 0.4, 0);
                }
            }

            @Override
            public void departure(Player player, Location from) {
                from.getWorld().spawnParticle(Particle.ANGRY_VILLAGER, from.clone().add(0, 1.2, 0), 10, 0.6, 0.6, 0.6, 0);
                from.getWorld().spawnParticle(Particle.POOF, from.clone().add(0, 1, 0), 10, 0.3, 0.5, 0.3, 0.05);
            }
        };
    }

    private static WarpEffect foodWarp() {
        return new WarpEffect("food_warp", EffectCategory.WARP, "食べ物の雨", Material.CAKE,
                "パン、クッキー、ケーキ…頭の上から食べ物が降ってくる") {
            @Override
            public void tick(Player player, Location destination, int elapsed, int total) {
                if (elapsed % 2 != 0) {
                    return;
                }
                ThreadLocalRandom random = Fx.random();
                Location feet = player.getLocation();
                ItemStack food = new ItemStack(FOODS[random.nextInt(FOODS.length)]);
                feet.getWorld().spawnParticle(Particle.ITEM, feet.getX() + random.nextDouble(-1, 1), feet.getY() + 3,
                        feet.getZ() + random.nextDouble(-1, 1), 1, 0, 0, 0, 0, food);
            }
        };
    }

    private static WarpEffect slimeWarp() {
        return new WarpEffect("slime_warp", EffectCategory.WARP, "ネバネバ", Material.SLIME_BLOCK,
                "スライムの粒がボヨンボヨン跳ねまわる") {
            @Override
            public void tick(Player player, Location destination, int elapsed, int total) {
                Location feet = player.getLocation();
                // A bouncing ring: up and down twice a second.
                double bounce = Math.abs(Math.sin(elapsed * Math.PI / 10)) * 1.5;
                if (elapsed % 2 == 0) {
                    Fx.ring(feet.getWorld(), Particle.ITEM_SLIME, feet, bounce + 0.1, 0.9, 8, elapsed * 0.2, null);
                }
            }

            @Override
            public void departure(Player player, Location from) {
                from.getWorld().spawnParticle(Particle.ITEM_SLIME, from.clone().add(0, 0.5, 0), 30, 0.5, 0.5, 0.5, 0.1);
            }
        };
    }

    // ---- At the destination

    private static WarpEffect spotlightDestination() {
        return new WarpEffect("spotlight_destination", EffectCategory.DESTINATION, "主役登場", Material.GLOWSTONE,
                "ワープ先にスポットライトが当たり、到着で拍手代わりのキラキラ") {
            @Override
            public void tick(Player player, Location destination, int elapsed, int total) {
                if (!Fx.loaded(destination) || elapsed % 3 != 0) {
                    return;
                }
                World world = destination.getWorld();
                // A cone of light from high above down onto the spot.
                for (int i = 0; i < 12; i++) {
                    double u = i / 12.0;
                    double a = elapsed * 0.2 + i * 1.7;
                    double r = 0.2 + 0.8 * u;
                    Fx.dot(world, Particle.END_ROD, destination.getX() + Math.cos(a) * r, destination.getY() + 6 - u * 6,
                            destination.getZ() + Math.sin(a) * r, null);
                }
            }

            @Override
            public void arrival(Player player, Location at) {
                at.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING, at.clone().add(0, 1, 0), 40, 0.5, 0.8, 0.5, 0.3);
                at.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, at.clone().add(0, 1, 0), 20, 0.8, 0.8, 0.8, 0);
            }
        };
    }

    private static WarpEffect confettiDestination() {
        return new WarpEffect("confetti_destination", EffectCategory.DESTINATION, "紙吹雪", Material.PAPER,
                "到着したらくす玉が割れて紙吹雪が降る") {
            @Override
            public void tick(Player player, Location destination, int elapsed, int total) {
                if (Fx.loaded(destination) && elapsed % 4 == 0) {
                    Particle.DustOptions ball = new Particle.DustOptions(Color.fromRGB(255, 215, 0), 2f);
                    destination.getWorld().spawnParticle(Particle.DUST, destination.clone().add(0, 3.5, 0), 3, 0.15, 0.15, 0.15, 0, ball);
                }
            }

            @Override
            public void arrival(Player player, Location at) {
                World world = at.getWorld();
                ThreadLocalRandom random = Fx.random();
                for (int wave = 0; wave < 6; wave++) {
                    double top = 3.5 - wave * 0.5;
                    Fx.later(wave * 3L, () -> {
                        for (int i = 0; i < 25; i++) {
                            Particle.DustOptions colour = new Particle.DustOptions(CONFETTI[random.nextInt(CONFETTI.length)], 1.2f);
                            Fx.dot(world, Particle.DUST, at.getX() + random.nextDouble(-1.5, 1.5), at.getY() + top + random.nextDouble(0.5),
                                    at.getZ() + random.nextDouble(-1.5, 1.5), colour);
                        }
                    });
                }
            }
        };
    }

    private static WarpEffect eggDestination() {
        ItemStack egg = new ItemStack(Material.EGG);
        return new WarpEffect("egg_destination", EffectCategory.DESTINATION, "生タマゴ", Material.TURTLE_EGG,
                "到着した瞬間、頭でタマゴが割れる") {
            @Override
            public void tick(Player player, Location destination, int elapsed, int total) {
                if (Fx.loaded(destination) && elapsed % 8 == 0) {
                    Fx.dot(destination.getWorld(), Particle.ITEM, destination.getX(), destination.getY() + 3, destination.getZ(), egg);
                }
            }

            @Override
            public void arrival(Player player, Location at) {
                World world = at.getWorld();
                world.spawnParticle(Particle.EGG_CRACK, at.clone().add(0, 2, 0), 25, 0.25, 0.1, 0.25, 0.05);
                world.spawnParticle(Particle.ITEM, at.clone().add(0, 2, 0), 12, 0.2, 0.1, 0.2, 0.1, egg);
                Particle.DustOptions yolk = new Particle.DustOptions(Color.fromRGB(255, 200, 0), 1.3f);
                for (int i = 1; i <= 8; i++) {
                    double y = 2 - i * 0.2;
                    Fx.later(i, () -> world.spawnParticle(Particle.DUST, at.clone().add(0, y, 0), 4, 0.25, 0.05, 0.25, 0, yolk));
                }
            }
        };
    }

    private static WarpEffect slimeDestination() {
        return new WarpEffect("slime_destination", EffectCategory.DESTINATION, "ベチャッ", Material.HONEY_BLOCK,
                "到着でスライムがベチャッと広がる") {
            @Override
            public void tick(Player player, Location destination, int elapsed, int total) {
                if (Fx.loaded(destination) && elapsed % 5 == 0) {
                    destination.getWorld().spawnParticle(Particle.ITEM_SLIME, destination.clone().add(0, 0.2, 0), 3, 0.4, 0, 0.4, 0);
                }
            }

            @Override
            public void arrival(Player player, Location at) {
                Fx.ripple(at, Particle.ITEM_SLIME, 5, 0.4, 0.45, null);
                at.getWorld().spawnParticle(Particle.ITEM_SLIME, at.clone().add(0, 0.5, 0), 40, 0.6, 0.3, 0.6, 0.2);
            }
        };
    }
}
