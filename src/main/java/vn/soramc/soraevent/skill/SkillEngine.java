package vn.soramc.soraevent.skill;

import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;
import vn.soramc.soraevent.SoraEventPlugin;
import vn.soramc.soraevent.api.EventItemDefinition;
import vn.soramc.soraevent.api.SkillSpec;
import vn.soramc.soraevent.api.SkillType;

import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Bộ máy chạy kỹ năng & hiệu ứng vĩnh viễn nằm ở tầng Core của SoraEvent.
 * Hỗ trợ cận chiến, tầm xa (Cung/Nỏ/Đinh Ba Projectile), chuột phải và thụ động 24/7.
 */
public final class SkillEngine implements Listener {

    private final SoraEventPlugin plugin;
    private final Map<String, Long> cooldowns = new ConcurrentHashMap<>();
    private BukkitTask auraTask;

    public SkillEngine(SoraEventPlugin plugin) {
        this.plugin = plugin;
    }

    public void startTasks() {
        long interval = Math.max(5L, plugin.getConfig().getLong("skills.aura-interval-ticks", 10L));
        auraTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickPassiveEffects, interval, interval);
    }

    public void stopTasks() {
        if (auraTask != null) {
            auraTask.cancel();
            auraTask = null;
        }
    }

    private void tickPassiveEffects() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.isDead()) continue;
            checkPassiveItem(player, player.getInventory().getItemInMainHand());
            for (ItemStack armor : player.getInventory().getArmorContents()) {
                if (armor != null && !armor.getType().isAir()) {
                    checkPassiveItem(player, armor);
                }
            }
        }
    }

    private void checkPassiveItem(Player player, ItemStack stack) {
        if (stack == null || stack.getType().isAir()) return;
        Optional<String> itemIdOpt = plugin.getItemFactory().getEventItemId(stack);
        if (itemIdOpt.isEmpty()) return;
        Optional<EventItemDefinition> defOpt = plugin.getSeasonManager().getItemDefinition(itemIdOpt.get());
        if (defOpt.isEmpty()) return;

        int level = plugin.getItemFactory().getItemLevel(stack);
        for (SkillSpec spec : defOpt.get().getSkills()) {
            if (level < spec.getMinLevel()) continue;
            if (spec.getType() == SkillType.PARTICLE_AURA) {
                Particle particle = parseParticle(spec.getParam("particle", "SNOWFLAKE"));
                int count = Math.max(1, Math.min(20, parseInt(spec.getParam("count", "2"), 2)));
                double spread = Math.max(0.1, Math.min(2.0, parseDouble(spec.getParam("spread", "0.35"), 0.35)));
                player.getWorld().spawnParticle(particle, player.getLocation().add(0, 1.0, 0), count, spread, 0.4, spread, 0.01);
            } else if (spec.getType() == SkillType.PASSIVE_POTION) {
                PotionEffectType type = parsePotionEffect(spec.getParam("effect", "speed"));
                if (type != null) {
                    int amp = Math.max(0, Math.min(10, (int) spec.getPower() - 1));
                    player.addPotionEffect(new PotionEffect(type, Math.max(40, spec.getDurationTicks()), amp, true, false, false));
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCombat(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof LivingEntity target)) return;

        Player attacker;
        boolean isMelee;
        if (event.getDamager() instanceof Player p) {
            attacker = p;
            isMelee = true;
        } else if (event.getDamager() instanceof Projectile proj && proj.getShooter() instanceof Player p) {
            attacker = p;
            isMelee = false;
        } else {
            return;
        }
        if (target.equals(attacker)) return;

        // Lấy vũ khí từ tay chính; nếu bắn cung/nỏ ở tay phụ thì tự kiểm tra tay phụ
        ItemStack weapon = attacker.getInventory().getItemInMainHand();
        Optional<String> itemIdOpt = plugin.getItemFactory().getEventItemId(weapon);
        if (itemIdOpt.isEmpty() && !isMelee) {
            ItemStack offhand = attacker.getInventory().getItemInOffHand();
            Optional<String> offOpt = plugin.getItemFactory().getEventItemId(offhand);
            if (offOpt.isPresent()) {
                weapon = offhand;
                itemIdOpt = offOpt;
            }
        }
        if (itemIdOpt.isEmpty()) return;

        Optional<EventItemDefinition> defOpt = plugin.getSeasonManager().getItemDefinition(itemIdOpt.get());
        if (defOpt.isEmpty()) return;

        int level = plugin.getItemFactory().getItemLevel(weapon);
        double minFall = plugin.getConfig().getDouble("skills.mace-min-fall-distance", 1.5);

        for (SkillSpec spec : defOpt.get().getSkills()) {
            if (level < spec.getMinLevel()) continue;
            if (spec.getChance() > 0 && spec.getChance() < 1.0 && ThreadLocalRandom.current().nextDouble() > spec.getChance()) {
                continue;
            }
            String cdKey = itemIdOpt.get() + ":" + spec.getType().name();
            switch (spec.getType()) {
                case FREEZE_SLOW -> {
                    if (!checkAndSetCooldown(attacker.getUniqueId(), cdKey, spec.getCooldownSeconds())) continue;
                    int dur = Math.max(40, spec.getDurationTicks());
                    int amp = Math.max(0, (int) spec.getPower() - 1);
                    target.setFreezeTicks(Math.max(target.getFreezeTicks(), dur));
                    target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, dur, amp));
                    target.getWorld().spawnParticle(parseParticle(spec.getParam("particle", "SNOWFLAKE")),
                            target.getLocation().add(0, 1.0, 0), 10, 0.4, 0.5, 0.4, 0.02);
                    playSoundParam(target.getLocation(), spec.getParam("sound", ""), 0.8f, 1.1f);
                }
                case MACE_SMASH_FROST -> {
                    if (!isMelee || weapon.getType() != Material.MACE || attacker.getFallDistance() <= (float) minFall) continue;
                    if (!checkAndSetCooldown(attacker.getUniqueId(), cdKey, spec.getCooldownSeconds())) continue;
                    int dur = Math.max(60, spec.getDurationTicks());
                    target.setFreezeTicks(Math.max(target.getFreezeTicks(), dur));
                    target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, dur, 2));
                    double bonus = Math.max(0.0, spec.getPower());
                    event.setDamage(event.getDamage() + bonus);
                    target.getWorld().spawnParticle(parseParticle(spec.getParam("particle", "SNOWFLAKE")),
                            target.getLocation().add(0, 0.8, 0), 24, 1.0, 0.4, 1.0, 0.05);
                    playSoundParam(target.getLocation(), spec.getParam("sound", "block.glass.break"), 0.9f, 1.2f);
                }
                case LIFESTEAL -> {
                    if (attacker.isDead() || attacker.getHealth() <= 0) continue;
                    if (!checkAndSetCooldown(attacker.getUniqueId(), cdKey, spec.getCooldownSeconds())) continue;
                    double heal = event.getFinalDamage() * (spec.getPower() / 100.0);
                    var maxAttr = attacker.getAttribute(Attribute.MAX_HEALTH);
                    if (maxAttr != null && heal > 0.1) {
                        attacker.setHealth(Math.min(maxAttr.getValue(), attacker.getHealth() + heal));
                        attacker.getWorld().spawnParticle(parseParticle(spec.getParam("particle", "HEART")),
                                attacker.getLocation().add(0, 1.6, 0), 2, 0.2, 0.2, 0.2, 0.01);
                    }
                }
                case BONUS_DAMAGE_PVE -> {
                    if (target instanceof Player) continue;
                    if (!checkAndSetCooldown(attacker.getUniqueId(), cdKey, spec.getCooldownSeconds())) continue;
                    event.setDamage(event.getDamage() * (1.0 + (spec.getPower() / 100.0)));
                }
                case FLAME_BURST -> {
                    if (!checkAndSetCooldown(attacker.getUniqueId(), cdKey, spec.getCooldownSeconds())) continue;
                    target.setFireTicks(Math.max(target.getFireTicks(), Math.max(40, spec.getDurationTicks())));
                    target.getWorld().spawnParticle(parseParticle(spec.getParam("particle", "FLAME")),
                            target.getLocation().add(0, 1.0, 0), 12, 0.4, 0.4, 0.4, 0.03);
                    playSoundParam(target.getLocation(), spec.getParam("sound", "entity.blaze.shoot"), 0.7f, 1.2f);
                }
                case ON_HIT_POTION -> {
                    PotionEffectType effectType = parsePotionEffect(spec.getParam("effect", "slowness"));
                    if (effectType == null) continue;
                    if (!checkAndSetCooldown(attacker.getUniqueId(), cdKey, spec.getCooldownSeconds())) continue;
                    int dur = Math.max(20, spec.getDurationTicks());
                    int amp = Math.max(0, Math.min(10, (int) spec.getPower() - 1));
                    target.addPotionEffect(new PotionEffect(effectType, dur, amp));
                    if (!spec.getParam("particle", "").isBlank()) {
                        target.getWorld().spawnParticle(parseParticle(spec.getParam("particle", "SNOWFLAKE")),
                                target.getLocation().add(0, 1.0, 0), 10, 0.4, 0.4, 0.4, 0.02);
                    }
                    playSoundParam(target.getLocation(), spec.getParam("sound", ""), 0.8f, 1.0f);
                }
                default -> {}
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onRightClick(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) return;

        Player player = event.getPlayer();
        ItemStack stack = event.getItem();
        if (stack == null || stack.getType().isAir()) return;

        Optional<String> itemIdOpt = plugin.getItemFactory().getEventItemId(stack);
        if (itemIdOpt.isEmpty()) return;
        Optional<EventItemDefinition> defOpt = plugin.getSeasonManager().getItemDefinition(itemIdOpt.get());
        if (defOpt.isEmpty()) return;

        int level = plugin.getItemFactory().getItemLevel(stack);
        boolean hasRightClickSkill = false;

        for (SkillSpec spec : defOpt.get().getSkills()) {
            if (level < spec.getMinLevel()) continue;
            String cdKey = itemIdOpt.get() + ":" + spec.getType().name();
            switch (spec.getType()) {
                case RIGHT_CLICK_DASH -> {
                    hasRightClickSkill = true;
                    if (!checkAndSetCooldown(player.getUniqueId(), cdKey, Math.max(1, spec.getCooldownSeconds()))) continue;
                    double speed = Math.max(0.5, Math.min(2.5, spec.getPower() > 0 ? spec.getPower() : 1.4));
                    Vector dir = player.getLocation().getDirection().normalize().multiply(speed);
                    dir.setY(Math.max(0.25, Math.min(0.8, dir.getY() + 0.2)));
                    player.setVelocity(dir);
                    player.getWorld().spawnParticle(parseParticle(spec.getParam("particle", "CLOUD")),
                            player.getLocation().add(0, 0.8, 0), 14, 0.3, 0.3, 0.3, 0.05);
                    playSoundParam(player.getLocation(), spec.getParam("sound", "entity.ender_dragon.flap"), 0.8f, 1.3f);
                }
                case RIGHT_CLICK_AOE -> {
                    hasRightClickSkill = true;
                    if (!checkAndSetCooldown(player.getUniqueId(), cdKey, Math.max(1, spec.getCooldownSeconds()))) continue;
                    double radius = Math.max(1.5, Math.min(12.0, parseDouble(spec.getParam("radius", "5.0"), 5.0)));
                    boolean allowPvp = Boolean.parseBoolean(spec.getParam("pvp", "false"));
                    double damage = Math.max(0.0, Math.min(50.0, spec.getPower()));
                    PotionEffectType eff = !spec.getParam("effect", "").isBlank()
                            ? parsePotionEffect(spec.getParam("effect", ""))
                            : null;
                    int dur = Math.max(20, spec.getDurationTicks());

                    for (Entity e : player.getNearbyEntities(radius, radius, radius)) {
                        if (!(e instanceof LivingEntity target) || target.equals(player)) continue;
                        if (target instanceof Player && !allowPvp) continue;
                        if (damage > 0) target.damage(damage, player);
                        if (eff != null) target.addPotionEffect(new PotionEffect(eff, dur, 1));
                    }
                    player.getWorld().spawnParticle(parseParticle(spec.getParam("particle", "EXPLOSION")),
                            player.getLocation().add(0, 1.0, 0), 16, radius * 0.35, 0.5, radius * 0.35, 0.03);
                    playSoundParam(player.getLocation(), spec.getParam("sound", "entity.generic.explode"), 0.8f, 1.1f);
                }
                case RIGHT_CLICK_LIGHTNING -> {
                    hasRightClickSkill = true;
                    if (!checkAndSetCooldown(player.getUniqueId(), cdKey, Math.max(1, spec.getCooldownSeconds()))) continue;
                    int range = (int) Math.max(4, Math.min(25, parseDouble(spec.getParam("radius", "12"), 12.0)));
                    Block targetBlock = player.getTargetBlockExact(range);
                    Location strikeLoc = targetBlock != null
                            ? targetBlock.getLocation().add(0.5, 1.0, 0.5)
                            : player.getLocation().add(player.getLocation().getDirection().normalize().multiply(Math.min(8, range)));
                    if (strikeLoc.getWorld() == null) continue;
                    strikeLoc.getWorld().strikeLightningEffect(strikeLoc);
                    double damage = Math.max(0.0, Math.min(50.0, spec.getPower()));
                    boolean allowPvp = Boolean.parseBoolean(spec.getParam("pvp", "false"));
                    if (damage > 0) {
                        for (Entity e : strikeLoc.getWorld().getNearbyEntities(strikeLoc, 3.0, 3.0, 3.0)) {
                            if (!(e instanceof LivingEntity target) || target.equals(player)) continue;
                            if (target instanceof Player && !allowPvp) continue;
                            target.damage(damage, player);
                        }
                    }
                    if (!spec.getParam("particle", "").isBlank()) {
                        strikeLoc.getWorld().spawnParticle(parseParticle(spec.getParam("particle", "ELECTRIC_SPARK")),
                                strikeLoc, 18, 0.6, 0.8, 0.6, 0.04);
                    }
                    playSoundParam(strikeLoc, spec.getParam("sound", "entity.lightning_bolt.thunder"), 0.7f, 1.2f);
                }
                case RIGHT_CLICK_BUFF -> {
                    hasRightClickSkill = true;
                    PotionEffectType eff = parsePotionEffect(spec.getParam("effect", "speed"));
                    if (eff == null) continue;
                    if (!checkAndSetCooldown(player.getUniqueId(), cdKey, Math.max(1, spec.getCooldownSeconds()))) continue;
                    int dur = Math.max(40, spec.getDurationTicks());
                    int amp = Math.max(0, Math.min(10, (int) spec.getPower() - 1));
                    player.addPotionEffect(new PotionEffect(eff, dur, amp));
                    player.getWorld().spawnParticle(parseParticle(spec.getParam("particle", "HAPPY_VILLAGER")),
                            player.getLocation().add(0, 1.0, 0), 14, 0.5, 0.6, 0.5, 0.03);
                    playSoundParam(player.getLocation(), spec.getParam("sound", "entity.player.levelup"), 0.8f, 1.3f);
                }
                default -> {}
            }
        }

        // Chặn vô tình đặt khối xuống đất và mất vật phẩm (VD: Chuông Giáng Sinh BELL) khi dùng kỹ năng chuột phải
        if (hasRightClickSkill && action == Action.RIGHT_CLICK_BLOCK && stack.getType().isBlock()) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onItemDrop(ItemSpawnEvent event) {
        Item entity = event.getEntity();
        ItemStack stack = entity.getItemStack();
        plugin.getItemFactory().syncItemInPlace(stack);

        Optional<String> itemIdOpt = plugin.getItemFactory().getEventItemId(stack);
        if (itemIdOpt.isEmpty()) return;
        Optional<EventItemDefinition> defOpt = plugin.getSeasonManager().getItemDefinition(itemIdOpt.get());
        if (defOpt.isEmpty()) return;

        int level = plugin.getItemFactory().getItemLevel(stack);
        for (SkillSpec spec : defOpt.get().getSkills()) {
            if (spec.getType() == SkillType.DROP_GLOW_NAME && level >= spec.getMinLevel()) {
                entity.setGlowing(true);
                if (stack.hasItemMeta() && stack.getItemMeta().hasDisplayName()) {
                    entity.customName(stack.getItemMeta().displayName());
                    entity.setCustomNameVisible(true);
                }
                break;
            }
        }
    }

    private boolean checkAndSetCooldown(UUID uuid, String skillKey, int cooldownSeconds) {
        if (cooldownSeconds <= 0) return true;
        String key = uuid + ":" + skillKey;
        long now = System.currentTimeMillis();
        long until = cooldowns.getOrDefault(key, 0L);
        if (now < until) return false;
        cooldowns.put(key, now + (cooldownSeconds * 1000L));
        return true;
    }

    private PotionEffectType parsePotionEffect(String name) {
        if (name == null || name.isBlank()) return null;
        NamespacedKey key = NamespacedKey.fromString(name.trim().toLowerCase(Locale.ROOT));
        if (key == null) return null;
        return RegistryAccess.registryAccess().getRegistry(RegistryKey.MOB_EFFECT).get(key);
    }

    private void playSoundParam(Location loc, String soundName, float volume, float pitch) {
        if (loc == null || loc.getWorld() == null || soundName == null || soundName.isBlank()) return;
        String normalized = soundName.trim().toLowerCase(Locale.ROOT).replace('_', '.');
        NamespacedKey key = NamespacedKey.fromString(normalized);
        if (key == null) return;
        Sound sound = RegistryAccess.registryAccess().getRegistry(RegistryKey.SOUND_EVENT).get(key);
        if (sound != null) {
            loc.getWorld().playSound(loc, sound, volume, pitch);
        }
    }

    private Particle parseParticle(String name) {
        if (name == null || name.isBlank()) return Particle.SNOWFLAKE;
        try {
            return Particle.valueOf(name.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            plugin.getLogger().warning("Particle không hợp lệ '" + name + "', dùng mặc định SNOWFLAKE.");
            return Particle.SNOWFLAKE;
        }
    }

    private int parseInt(String val, int def) {
        if (val == null || val.isBlank()) return def;
        try {
            return Integer.parseInt(val.trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private double parseDouble(String val, double def) {
        if (val == null || val.isBlank()) return def;
        try {
            return Double.parseDouble(val.trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        String prefix = event.getPlayer().getUniqueId() + ":";
        cooldowns.keySet().removeIf(k -> k.startsWith(prefix));
    }
}
