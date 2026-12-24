package ru.funnyitems;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.FishHook;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class FunnyItems extends JavaPlugin implements Listener {

    private final Map<UUID, Long> frozenPlayers = new HashMap<>();
    private final Set<UUID> stuckHooks = new HashSet<>();

    @Override
    public void onEnable() {
        Bukkit.getPluginManager().registerEvents(this, this);
    }

    @EventHandler
    public void onEntityHit(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player attacker)) return;
        if (!(event.getEntity() instanceof LivingEntity target)) return;

        ItemStack item = attacker.getInventory().getItemInMainHand();
        Material type = item.getType();

        // 1. Сырая треска, лосось, тропическая рыба -> отталкивание на ~2 блока без урона
        if (type == Material.COD || type == Material.SALMON || type == Material.TROPICAL_FISH) {
            event.setCancelled(true);
            Vector direction = target.getLocation().toVector().subtract(attacker.getLocation().toVector());
            if (direction.lengthSquared() == 0) {
                direction = attacker.getLocation().getDirection();
            }
            direction.setY(0).normalize().multiply(0.95).setY(0.32);
            target.setVelocity(direction);
            target.getWorld().playSound(target.getLocation(), Sound.ENTITY_SLIME_ATTACK, 1.0f, 1.2f);
            return;
        }

        // 2. Рыба фугу -> тошнота на 10 минут (12000 тиков) игроку
        if (type == Material.PUFFERFISH && target instanceof Player victim) {
            victim.addPotionEffect(new PotionEffect(PotionEffectType.NAUSEA, 12000, 0));
            victim.getWorld().playSound(victim.getLocation(), Sound.ENTITY_PUFFER_FISH_BLOW_OUT, 1.0f, 1.0f);
            return;
        }

        // 3. Обычная палка -> заморозка игрока на 3 секунды (3000 мс)
        if (type == Material.STICK && target instanceof Player victim) {
            frozenPlayers.put(victim.getUniqueId(), System.currentTimeMillis() + 3000L);
            victim.getWorld().playSound(victim.getLocation(), Sound.BLOCK_GLASS_BREAK, 1.0f, 0.8f);
        }
    }

    @EventHandler
    public void onFrozenMove(PlayerMoveEvent event) {
        Player player = event.getPlayer();
        Long until = frozenPlayers.get(player.getUniqueId());
        if (until == null) return;

        if (System.currentTimeMillis() >= until) {
            frozenPlayers.remove(player.getUniqueId());
            return;
        }

        Location from = event.getFrom();
        Location to = event.getTo();
        if (from.getX() != to.getX() || from.getY() != to.getY() || from.getZ() != to.getZ()) {
            Location locked = from.clone();
            locked.setYaw(to.getYaw());
            locked.setPitch(to.getPitch());
            event.setTo(locked);
        }
    }

    // 4. Крюк-кошка: фиксация поплавка при попадании в блок
    @EventHandler
    public void onHookHitBlock(ProjectileHitEvent event) {
        if (!(event.getEntity() instanceof FishHook hook)) return;
        if (event.getHitBlock() != null) {
            stuckHooks.add(hook.getUniqueId());
            hook.setGravity(false);
            hook.setVelocity(new Vector(0, 0, 0));
            hook.getWorld().playSound(hook.getLocation(), Sound.BLOCK_CHAIN_PLACE, 1.0f, 1.4f);
        }
    }

    // Притягивание игрока к поплавку при сматывании удочки
    @EventHandler
    public void onFishReel(PlayerFishEvent event) {
        FishHook hook = event.getHook();
        Player player = event.getPlayer();

        if (event.getState() == PlayerFishEvent.State.REEL_IN || event.getState() == PlayerFishEvent.State.IN_GROUND) {
            boolean isNearBlock = false;
            Block hookBlock = hook.getLocation().getBlock();
            for (BlockFace face : new BlockFace[]{BlockFace.SELF, BlockFace.DOWN, BlockFace.UP, BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST}) {
                if (hookBlock.getRelative(face).getType().isSolid()) {
                    isNearBlock = true;
                    break;
                }
            }

            if (stuckHooks.remove(hook.getUniqueId()) || isNearBlock) {
                Vector pull = hook.getLocation().toVector().subtract(player.getLocation().toVector());
                double distance = pull.length();
                if (distance > 0.5) {
                    pull.normalize().multiply(Math.min(distance * 0.28, 2.4));
                    pull.setY(Math.max(pull.getY(), 0.45));
                    player.setVelocity(pull);
                    player.getWorld().playSound(player.getLocation(), Sound.ENTITY_BREEZE_JUMP, 0.8f, 1.3f);
                }
            }
        } else if (event.getState() == PlayerFishEvent.State.FAILED_ATTEMPT) {
            stuckHooks.remove(hook.getUniqueId());
        }
    }
}
