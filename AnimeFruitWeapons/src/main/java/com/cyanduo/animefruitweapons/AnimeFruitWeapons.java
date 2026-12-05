package com.cyanduo.animefruitweapons;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.HashSet;
import java.util.Set;

public final class AnimeFruitWeapons extends JavaPlugin implements Listener {
    private NamespacedKey weaponIdKey;
    private final Map<String, Weapon> weapons = new java.util.LinkedHashMap<>();
    private final Map<String, Long> cooldowns = new HashMap<>();
    private final Set<UUID> activeFlight = new HashSet<>();
    private final Set<UUID> fallProtection = new HashSet<>();
    private final Map<UUID, Integer> abilityCycles = new HashMap<>();
    private final Set<UUID> wasGrounded = new HashSet<>();
    private final Map<UUID, Long> lastJump = new HashMap<>();
    private final Map<UUID, Integer> jumpCounts = new HashMap<>();
    private record Weapon(String id, String name, Material material, String description) {}

    @Override
    public void onEnable() {
        weaponIdKey = new NamespacedKey(this, "weapon_id");
        new AnimeFruitModule(this);
        registerWeapons();
        getServer().getPluginManager().registerEvents(this, this);
        if (getCommand("weapons") != null) getCommand("weapons").setExecutor((sender, command, label, args) -> {
            if (!(sender instanceof Player player)) {
                sender.sendMessage("Only players can open this menu.");
                return true;
            }
            openWeaponsMenu(player);
            return true;
        });
        if (getCommand("giveweapon") != null) getCommand("giveweapon").setExecutor((sender, command, label, args) -> giveWeaponCommand(sender, args));
        getLogger().info("AnimeFruitWeapons enabled with " + weapons.size() + " weapon definitions.");
    }

    private void registerWeapons() {
        add("iron_harpoon", "Iron Harpoon", Material.NETHERITE_SWORD, "Right-click: pull nearby enemies toward you.");
        add("titan_harpoon", "Titan Harpoon", Material.NETHERITE_AXE, "Right-click: unleash a powerful ground slam.");
        add("abyssal_void_scythe", "Abyssal Void Scythe", Material.NETHERITE_HOE, "Right-click: weaken enemies in the void.");
        add("solar_flare_greatsword", "Solar Flare Greatsword", Material.NETHERITE_SWORD, "Right-click: burst into solar flames.");
        add("stormbringer_warhammer", "Stormbringer Warhammer", Material.NETHERITE_AXE, "Right-click: call lightning around you.");
        add("frostborn_frostblade", "Frostborn Frostblade", Material.NETHERITE_SWORD, "Right-click: freeze nearby enemies.");
        add("bloodmoon_vampire_dagger", "Bloodmoon Vampire Dagger", Material.NETHERITE_SWORD, "Passive: restore health when you hit enemies.");
        add("celestial_phantom_bow", "Celestial Phantom Bow", Material.BOW, "Arrows reveal and hinder their targets.");
        add("earthshaker_titan_gauntlet", "Earthshaker Titan Gauntlet", Material.NETHERITE_PICKAXE, "Right-click: shake the ground around you.");
        add("omega_god_harpoon", "Omega God-Harpoon", Material.MACE, "Right-click: unleash an omega shockwave.");
        add("omega_tapro_god_harpoon", "Omega Tapro God-Harpoon", Material.MACE, "Right-click: unleash the ultimate Tapro shockwave.");
    }

    private void add(String id, String name, Material material, String description) {
        weapons.put(id, new Weapon(id, name, material, description));
    }

    private ItemStack createWeapon(String id) {
        Weapon weapon = weapons.get(normalizeId(id));
        if (weapon == null) return null;
        ItemStack item = new ItemStack(weapon.material());
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text(ChatColor.AQUA + weapon.name()));
        List<Component> lore = new ArrayList<>();
        lore.add(Component.text(ChatColor.GRAY + weapon.description()));
        lore.add(Component.text(ChatColor.DARK_GRAY + "AnimeFruitWeapons"));
        meta.lore(lore);
        meta.getPersistentDataContainer().set(weaponIdKey, PersistentDataType.STRING, weapon.id());
        meta.addEnchant(Enchantment.UNBREAKING, 1, true);
        meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
        item.setItemMeta(meta);
        return item;
    }

    private String heldWeapon(Player player) {
        ItemStack item = player.getInventory().getItemInMainHand();
        if (item.getType().isAir() || !item.hasItemMeta()) return null;
        return item.getItemMeta().getPersistentDataContainer().get(weaponIdKey, PersistentDataType.STRING);
    }

    @EventHandler
    public void onWeaponAbility(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Player player = event.getPlayer();
        String id = heldWeapon(player);
        if (id == null || id.equals("bloodmoon_vampire_dagger") || id.equals("celestial_phantom_bow")) return;
        event.setCancelled(true);
        if (player.isSneaking()) {
            activateFlight(player);
            return;
        }
        long now = System.currentTimeMillis();
        long readyAt = cooldowns.getOrDefault(player.getUniqueId() + ":" + id, 0L);
        if (now < readyAt) {
            player.sendActionBar(Component.text(ChatColor.RED + "Ability cooldown: " + ((readyAt - now + 999) / 1000) + "s"));
            return;
        }
        int seconds = id.equals("omega_tapro_god_harpoon") ? 25 : id.equals("omega_god_harpoon") ? 18 : 12;
        cooldowns.put(player.getUniqueId() + ":" + id, now + seconds * 1000L);
        activateAbility(player, id);
    }

    private void activateAbility(Player player, String id) {
        Location center = player.getLocation();
        double radius = id.equals("omega_tapro_god_harpoon") ? 12 : id.equals("omega_god_harpoon") ? 9 : 7;
        List<LivingEntity> targets = player.getNearbyEntities(radius, radius, radius).stream()
                .filter(entity -> entity instanceof LivingEntity)
                .map(entity -> (LivingEntity) entity)
                .filter(entity -> entity != player)
                .toList();

        int phase = abilityCycles.merge(player.getUniqueId(), 1, Integer::sum) - 1;
        switch (id) {
            case "iron_harpoon" -> {
                if (phase % 2 == 0) {
                    for (LivingEntity target : targets) { Vector pull = player.getLocation().toVector().subtract(target.getLocation().toVector()).normalize().multiply(1.5); pull.setY(0.4); target.setVelocity(pull); target.damage(4, player); }
                } else {
                    for (LivingEntity target : targets) target.setHealth(Math.min(6.0, target.getHealth()));
                    player.getWorld().spawnParticle(Particle.END_ROD, center.clone().add(0, 12, 0), 80, 3, 6, 3, 0.1);
                }
                player.getWorld().spawnParticle(Particle.CRIT, center.clone().add(center.getDirection().multiply(2)), 35, 0.7, 0.7, 0.7, 0.15);
            }
            case "titan_harpoon" -> {
                if (phase % 3 == 0) { for (LivingEntity target : targets) { Vector pull = player.getLocation().toVector().subtract(target.getLocation().toVector()).normalize().multiply(2.4); pull.setY(0.6); target.setVelocity(pull); } }
                else if (phase % 3 == 1) { for (LivingEntity target : targets) target.damage(8, player); player.getWorld().spawnParticle(Particle.CRIT, center, 100, 5, 2, 5, 0.2); }
                else { for (LivingEntity target : targets) { target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 100, 10)); target.addPotionEffect(new PotionEffect(PotionEffectType.JUMP_BOOST, 100, 128)); } }
                player.getWorld().spawnParticle(Particle.CRIT, center, 60, 3, 1, 3, 0.2);
            }
            case "earthshaker_titan_gauntlet" -> {
                for (LivingEntity target : targets) {
                    target.damage(id.equals("titan_harpoon") ? 7 : 9, player);
                    Vector push = target.getLocation().toVector().subtract(player.getLocation().toVector()).normalize().multiply(1.25);
                    push.setY(0.65);
                    target.setVelocity(push);
                }
                player.getWorld().spawnParticle(Particle.EXPLOSION, center, 2);
                player.getWorld().playSound(center, Sound.ENTITY_GENERIC_EXPLODE, 1.2f, 0.8f);
            }
            case "abyssal_void_scythe" -> {
                if (phase % 2 == 1 && !targets.isEmpty()) { LivingEntity t = targets.get(0); player.teleport(t.getLocation().add(t.getLocation().getDirection().multiply(-1))); t.damage(16, player); }
                for (LivingEntity target : targets) {
                    target.addPotionEffect(new PotionEffect(PotionEffectType.WITHER, 80, 1));
                    target.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS, 100, 1));
                }
                player.getWorld().spawnParticle(Particle.PORTAL, center, 90, 3, 1, 3, 0.5);
            }
            case "solar_flare_greatsword" -> {
                if (phase % 2 == 0) { for (LivingEntity target : targets) target.damage(10, player); player.getWorld().spawnParticle(Particle.FLAME, center.clone().add(center.getDirection().multiply(8)), 100, 2, 2, 2, 0.1); }
                for (LivingEntity target : targets) {
                    target.setFireTicks(100);
                    target.damage(5, player);
                }
                player.getWorld().spawnParticle(Particle.FLAME, center, 100, 3, 1, 3, 0.08);
                player.getWorld().playSound(center, Sound.ITEM_FIRECHARGE_USE, 1, 0.7f);
            }
            case "stormbringer_warhammer" -> {
                if (phase % 2 == 1) { for (LivingEntity target : targets) target.setVelocity(new Vector(0, 2.2, 0)); }
                for (LivingEntity target : targets) {
                    target.getWorld().strikeLightningEffect(target.getLocation());
                    target.damage(6, player);
                }
                player.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, center, 65, 3, 1.5, 3, 0.2);
            }
            case "frostborn_frostblade" -> {
                if (phase % 2 == 1) for (LivingEntity target : targets) target.addPotionEffect(new PotionEffect(PotionEffectType.JUMP_BOOST, 100, 128));
                for (LivingEntity target : targets) {
                    target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 100, 4));
                    target.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS, 80, 0));
                }
                player.getWorld().spawnParticle(Particle.SNOWFLAKE, center, 100, 3, 1, 3, 0.1);
                player.getWorld().playSound(center, Sound.BLOCK_GLASS_BREAK, 1, 0.7f);
            }
            case "bloodmoon_vampire_dagger" -> { for (LivingEntity target : targets) target.damage(8, player); player.setHealth(Math.min(player.getMaxHealth(), player.getHealth() + 6)); }
            case "celestial_phantom_bow" -> { player.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, 60, 0)); player.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 60, 4)); }
            case "omega_god_harpoon", "omega_tapro_god_harpoon" -> {
                player.setAllowFlight(true); player.setFlying(true);
                double damage = id.equals("omega_tapro_god_harpoon") ? 14 : 10;
                for (LivingEntity target : targets) {
                    target.damage(damage, player);
                    Vector launch = target.getLocation().toVector().subtract(player.getLocation().toVector()).normalize().multiply(1.6);
                    launch.setY(1.0);
                    target.setVelocity(launch);
                    target.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, 100, 0));
                }
                player.getWorld().spawnParticle(Particle.END_ROD, center, 120, radius / 2, 1.5, radius / 2, 0.15);
                player.getWorld().playSound(center, Sound.ENTITY_WARDEN_SONIC_BOOM, 1, 0.8f);
            }
        }
        player.sendActionBar(Component.text(ChatColor.AQUA + "Ability used! " + ChatColor.GRAY + "Cooldown started."));
    }


    private void activateFlight(Player player) {
        UUID uuid = player.getUniqueId();
        if (player.getGameMode() == org.bukkit.GameMode.CREATIVE || player.getGameMode() == org.bukkit.GameMode.SPECTATOR) {
            player.sendActionBar(Component.text(ChatColor.YELLOW + "Flight is already available in this game mode."));
            return;
        }
        String key = uuid + ":flight";
        long now = System.currentTimeMillis();
        long readyAt = cooldowns.getOrDefault(key, 0L);
        if (now < readyAt) {
            player.sendActionBar(Component.text(ChatColor.RED + "Flight cooldown: " + ((readyAt - now + 999) / 1000) + "s"));
            return;
        }
        if (activeFlight.contains(uuid)) return;
        cooldowns.put(key, now + 35000L);
        activeFlight.add(uuid);
        fallProtection.add(uuid);
        player.setAllowFlight(true);
        player.setFlying(true);
        player.setFlySpeed(0.08f);
        player.getWorld().spawnParticle(Particle.END_ROD, player.getLocation().add(0, 1, 0), 35, 0.5, 0.7, 0.5, 0.08);
        player.playSound(player.getLocation(), Sound.ITEM_ELYTRA_FLYING, 1.0f, 1.2f);
        player.sendActionBar(Component.text(ChatColor.AQUA + "FLIGHT ACTIVATED " + ChatColor.GRAY + "(6 seconds)"));
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (!player.isOnline()) {
                activeFlight.remove(uuid);
                return;
            }
            activeFlight.remove(uuid);
            player.setFlying(false);
            if (player.getGameMode() != org.bukkit.GameMode.CREATIVE && player.getGameMode() != org.bukkit.GameMode.SPECTATOR) {
                player.setAllowFlight(false);
            }
            player.sendActionBar(Component.text(ChatColor.YELLOW + "Flight ended. Fall protection lasts until you land."));
            if (player.isOnGround()) fallProtection.remove(uuid);
        }, 120L);
    }

    @EventHandler
    public void onFallDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        if (event.getCause() == EntityDamageEvent.DamageCause.FALL && fallProtection.contains(player.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onFlightLanding(PlayerMoveEvent event) {
        Player player = event.getPlayer();
        UUID uuid = player.getUniqueId();
        if (player.isOnGround()) {
            wasGrounded.add(uuid);
            if (fallProtection.remove(uuid) && !activeFlight.contains(uuid))
                player.sendActionBar(Component.text(ChatColor.GREEN + "Landing safe. Fall protection ended."));
            return;
        }
        if (wasGrounded.remove(uuid)) {
            long now = System.currentTimeMillis();
            long previous = lastJump.getOrDefault(uuid, 0L);
            int count = now - previous > 1600L ? 1 : jumpCounts.getOrDefault(uuid, 0) + 1;
            jumpCounts.put(uuid, count);
            lastJump.put(uuid, now);
            if (count >= 3) {
                jumpCounts.put(uuid, 0);
                String id = heldWeapon(player);
                if (id != null && (id.equals("iron_harpoon") || id.equals("titan_harpoon") || id.equals("omega_god_harpoon"))) {
                    long ready = cooldowns.getOrDefault(uuid + ":ultimate:" + id, 0L);
                    if (now >= ready) {
                        long seconds = id.equals("iron_harpoon") ? 25L : id.equals("titan_harpoon") ? 10L : 8L;
                        cooldowns.put(uuid + ":ultimate:" + id, now + seconds * 1000L);
                        activateUltimate(player, id);
                    } else player.sendActionBar(Component.text(ChatColor.RED + "Ultimate cooldown: " + ((ready-now+999)/1000) + "s"));
                }
            }
        }
        if (!fallProtection.contains(uuid) || activeFlight.contains(uuid)) return;
    }

    private void activateUltimate(Player player, String id) {
        double radius = id.equals("iron_harpoon") ? 4.5 : id.equals("titan_harpoon") ? 25 : 50;
        Location center = player.getLocation();
        List<LivingEntity> targets = player.getNearbyEntities(radius, radius, radius).stream()
                .filter(e -> e instanceof LivingEntity && e != player)
                .map(e -> (LivingEntity)e).toList();
        for (LivingEntity target : targets) {
            if (id.equals("iron_harpoon")) {
                target.setHealth(Math.min(6.0, target.getHealth()));
                target.damage(1000.0, player);
            } else if (id.equals("titan_harpoon")) {
                target.damage(1000.0, player);
            } else {
                Vector pull = center.toVector().subtract(target.getLocation().toVector()).normalize().multiply(2.5);
                target.setVelocity(pull);
                target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 100, 10));
                target.damage(1000.0, player);
            }
        }
        player.getWorld().spawnParticle(Particle.END_ROD, center, 180, radius/3, 4, radius/3, 0.2);
        player.getWorld().playSound(center, Sound.ENTITY_WARDEN_SONIC_BOOM, 2f, 0.55f);
        player.sendMessage(ChatColor.LIGHT_PURPLE + "ULTIMATE ACTIVATED!");
    }

    @EventHandler
    public void onUltimateKillLootVacuum(EntityDeathEvent event) {
        Player killer = event.getEntity().getKiller();
        if (killer == null || !"omega_tapro_god_harpoon".equals(heldWeapon(killer))) return;
        Location deathLocation = event.getEntity().getLocation();
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (!killer.isOnline()) return;
            int collected = 0;
            for (org.bukkit.entity.Entity nearby : deathLocation.getWorld().getNearbyEntities(deathLocation, 24, 24, 24)) {
                if (!(nearby instanceof Item dropped)) continue;
                ItemStack stack = dropped.getItemStack().clone();
                Map<Integer, ItemStack> leftovers = killer.getInventory().addItem(stack);
                int leftoverAmount = leftovers.values().stream().mapToInt(ItemStack::getAmount).sum();
                collected += stack.getAmount() - leftoverAmount;
                if (leftoverAmount == 0) {
                    dropped.remove();
                } else {
                    dropped.getItemStack().setAmount(leftoverAmount);
                    dropped.teleport(killer.getLocation());
                }
            }
            if (collected > 0) {
                killer.sendActionBar(Component.text(ChatColor.GOLD + "TAPRO LOOT VACUUM: +" + collected + " items"));
                killer.getWorld().spawnParticle(Particle.PORTAL, killer.getLocation().add(0, 1, 0), 45, 0.7, 0.7, 0.7, 0.2);
                killer.playSound(killer.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.8f, 1.4f);
            }
        }, 1L);
    }

    @EventHandler
    public void onVampireHit(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player player)) return;
        String held = heldWeapon(player);
        if (!"bloodmoon_vampire_dagger".equals(held) && !"omega_god_harpoon".equals(held) && !"omega_tapro_god_harpoon".equals(held)) return;
        double newHealth = Math.min(player.getMaxHealth(), player.getHealth() + Math.max(1.0, event.getFinalDamage() * (held.startsWith("omega_") ? 0.5 : 0.5)));
        player.setHealth(newHealth);
        player.getWorld().spawnParticle(Particle.DAMAGE_INDICATOR, player.getLocation().add(0, 1, 0), 8, 0.3, 0.4, 0.3, 0.1);
    }

    @EventHandler
    public void onPhantomArrowHit(ProjectileHitEvent event) {
        if (!(event.getEntity().getShooter() instanceof Player player)) return;
        if (!"celestial_phantom_bow".equals(heldWeapon(player))) return;
        if (event.getHitEntity() instanceof LivingEntity target) {
            target.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, 100, 0));
            target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 60, 1));
            target.getWorld().spawnParticle(Particle.END_ROD, target.getLocation().add(0, 1, 0), 18, 0.4, 0.5, 0.4, 0.05);
        }
    }

    private void openWeaponsMenu(Player player) {
        WeaponsMenuHolder holder = new WeaponsMenuHolder();
        Inventory menu = Bukkit.createInventory(holder, 27, Component.text("Anime Fruit Weapons"));
        holder.setInventory(menu);
        int slot = 0;
        for (String id : weapons.keySet()) {
            if (slot >= menu.getSize()) break;
            menu.setItem(slot++, createWeapon(id));
        }
        player.openInventory(menu);
    }

    @EventHandler
    public void onWeaponsMenuClick(org.bukkit.event.inventory.InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof WeaponsMenuHolder)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (event.getClickedInventory() != event.getView().getTopInventory()) return;
        ItemStack clicked = event.getCurrentItem();
        if (clicked == null || !clicked.hasItemMeta()) return;
        String id = clicked.getItemMeta().getPersistentDataContainer().get(weaponIdKey, PersistentDataType.STRING);
        if (id == null) return;
        ItemStack reward = createWeapon(id);
        if (reward != null) {
            Map<Integer, ItemStack> leftovers = player.getInventory().addItem(reward);
            leftovers.values().forEach(item -> player.getWorld().dropItemNaturally(player.getLocation(), item));
            player.sendMessage(ChatColor.GREEN + "You received " + weapons.get(id).name() + "!");
        }
        player.closeInventory();
    }

    private boolean giveWeaponCommand(org.bukkit.command.CommandSender sender, String[] args) {
        if (args.length < 1 || args.length > 2) {
            sender.sendMessage(ChatColor.RED + "Usage: /giveweapon <weapon-id> [player]");
            sender.sendMessage(ChatColor.GRAY + "Weapon IDs: " + String.join(", ", weapons.keySet()));
            return true;
        }
        Player target;
        if (args.length == 2) {
            target = Bukkit.getPlayerExact(args[1]);
            if (target == null) {
                sender.sendMessage(ChatColor.RED + "Player not found or not online.");
                return true;
            }
        } else if (sender instanceof Player player) {
            target = player;
        } else {
            sender.sendMessage(ChatColor.RED + "Console usage: /giveweapon <weapon-id> <player>");
            return true;
        }
        ItemStack item = createWeapon(args[0]);
        if (item == null) {
            sender.sendMessage(ChatColor.RED + "Unknown weapon ID.");
            return true;
        }
        Map<Integer, ItemStack> leftovers = target.getInventory().addItem(item);
        leftovers.values().forEach(leftover -> target.getWorld().dropItemNaturally(target.getLocation(), leftover));
        sender.sendMessage(ChatColor.GREEN + "Gave " + weapons.get(normalizeId(args[0])).name() + " to " + target.getName() + ".");
        return true;
    }

    private String normalizeId(String raw) {
        return raw.toLowerCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
    }

    private final class WeaponsMenuHolder implements InventoryHolder {
        private Inventory inventory;
        private void setInventory(Inventory inventory) { this.inventory = inventory; }
        @Override public Inventory getInventory() { return inventory; }
    }
}