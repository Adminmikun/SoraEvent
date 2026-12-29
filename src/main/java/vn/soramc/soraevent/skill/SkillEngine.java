package vn.soramc.soraevent.skill;

import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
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
 * Bộ máy chạy kỹ năng vĩnh viễn nằm ở tầng Core của SoraEvent.
 * Chạy 24/7 cho mọi vật phẩm đã từng đăng ký (kể cả khi plugin mùa phụ đã bị xóa).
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
                int count = Math.max(1, Math.min(15, parseInt(spec.getParam("count", "2"), 2)));
                player.getWorld().spawnParticle(particle, player.getLocation().add(0, 1.0, 0), count, 0.35, 0.4, 0.35, 0.01);
            } else if (spec.getType() == SkillType.PASSIVE_POTION) {
                String effName = spec.getParam("effect", "speed").toLowerCase(Locale.ROOT);
                NamespacedKey key = NamespacedKey.fromString(effName);
                PotionEffectType type = key != null
                        ? RegistryAccess.registryAccess().getRegistry(RegistryKey.MOB_EFFECT).get(key)
                        : null;
                if (type != null) {
                    int amp = Math.max(0, (int) spec.getPower() - 1);
                    player.addPotionEffect(new PotionEffect(type, Math.max(40, spec.getDurationTicks()), amp, true, false, false));
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCombat(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player attacker)) return;
        if (!(event.getEntity() instanceof LivingEntity target)) return;

        ItemStack weapon = attacker.getInventory().getItemInMainHand();
        if (weapon.getType().isAir()) return;

        Optional<String> itemIdOpt = plugin.getItemFactory().getEventItemId(weapon);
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
                    target.getWorld().spawnParticle(Particle.SNOWFLAKE, target.getLocation().add(0, 1.0, 0), 10, 0.4, 0.5, 0.4, 0.02);
                }
                case MACE_SMASH_FROST -> {
                    if (weapon.getType() != Material.MACE || attacker.getFallDistance() <= (float) minFall) continue;
                    if (!checkAndSetCooldown(attacker.getUniqueId(), cdKey, spec.getCooldownSeconds())) continue;
                    int dur = Math.max(60, spec.getDurationTicks());
                    target.setFreezeTicks(Math.max(target.getFreezeTicks(), dur));
                    target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, dur, 2));
                    double bonus = Math.max(0.0, spec.getPower());
                    event.setDamage(event.getDamage() + bonus);
                    target.getWorld().spawnParticle(Particle.SNOWFLAKE, target.getLocation().add(0, 0.8, 0), 24, 1.0, 0.4, 1.0, 0.05);
                    target.getWorld().playSound(target.getLocation(), Sound.BLOCK_GLASS_BREAK, 0.9f, 1.2f);
                }
                case LIFESTEAL -> {
                    if (attacker.isDead() || attacker.getHealth() <= 0) continue;
                    if (!checkAndSetCooldown(attacker.getUniqueId(), cdKey, spec.getCooldownSeconds())) continue;
                    double heal = event.getFinalDamage() * (spec.getPower() / 100.0);
                    var maxAttr = attacker.getAttribute(Attribute.MAX_HEALTH);
                    if (maxAttr != null && heal > 0.1) {
                        attacker.setHealth(Math.min(maxAttr.getValue(), attacker.getHealth() + heal));
                        attacker.getWorld().spawnParticle(Particle.HEART, attacker.getLocation().add(0, 1.6, 0), 2, 0.2, 0.2, 0.2, 0.01);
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
                    target.getWorld().spawnParticle(Particle.FLAME, target.getLocation().add(0, 1.0, 0), 12, 0.4, 0.4, 0.4, 0.03);
                }
                default -> {}
            }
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
            plugin.getLogger().warning("Giá trị số nguyên không hợp lệ '" + val + "', dùng mặc định " + def);
            return def;
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        String prefix = event.getPlayer().getUniqueId() + ":";
        cooldowns.keySet().removeIf(k -> k.startsWith(prefix));
    }
}
