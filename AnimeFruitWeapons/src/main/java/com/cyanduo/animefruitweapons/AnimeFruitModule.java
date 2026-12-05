package com.cyanduo.animefruitweapons;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Vex;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerInteractEvent;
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

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class AnimeFruitModule implements Listener {
    private final JavaPlugin plugin;
    private final NamespacedKey fruitKey;
    private final Map<UUID, Resources> resources = new HashMap<>();
    private final Map<UUID, Long> cooldowns = new HashMap<>();
    private final String[] ids = {"asta", "naruto", "luffy", "goku", "sung_jinwoo", "gojo"};
    private final String[] names = {"Asta", "Naruto", "Luffy", "Goku", "Sung Jinwoo", "Gojo"};
    private final String[] powers = {
            "Anti-magic burst: strength and resistance",
            "Nine-Tails rush: speed and nearby damage",
            "Gum-Gum guard: strength and resistance",
            "Saiyan burst: speed, jump and shockwave",
            "Shadow monarch: summon a temporary shadow",
            "Infinity: resistance and slow nearby enemies"
    };

    private static final class Resources {
        double stamina = 100;
        double mana = 100;
        double fatigue = 0;
    }

    public AnimeFruitModule(JavaPlugin plugin) {
        this.plugin = plugin;
        this.fruitKey = new NamespacedKey(plugin, "anime_fruit_character");
        Bukkit.getPluginManager().registerEvents(this, plugin);
        if (plugin.getCommand("fruit") != null) {
            plugin.getCommand("fruit").setExecutor((sender, command, label, args) -> {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage("Only players can open the fruit menu.");
                    return true;
                }
                openMenu(player);
                return true;
            });
        }
        if (plugin.getCommand("givefruit") != null) {
            plugin.getCommand("givefruit").setExecutor((sender, command, label, args) -> giveFruit(sender, args));
        }
        Bukkit.getScheduler().runTaskTimer(plugin, this::updateHud, 10L, 10L);
    }

    private void openMenu(Player player) {
        FruitHolder holder = new FruitHolder();
        Inventory menu = Bukkit.createInventory(holder, 9, Component.text("Choose Your Anime Fruit"));
        holder.inventory = menu;
        for (int i = 0; i < ids.length; i++) {
            ItemStack item = createFruit(ids[i]);
            menu.setItem(i + 1, item);
        }
        player.openInventory(menu);
    }

    private ItemStack createFruit(String id) {
        int index = indexOf(id);
        if (index < 0) return null;
        ItemStack item = new ItemStack(Material.ENCHANTED_GOLDEN_APPLE);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text(ChatColor.AQUA + names[index] + " Fruit"));
        meta.lore(java.util.List.of(
                Component.text(ChatColor.GRAY + powers[index]),
                Component.text(ChatColor.YELLOW + "Right-click to activate"),
                Component.text(ChatColor.DARK_GRAY + "AnimeFruitWeapons")
        ));
        meta.getPersistentDataContainer().set(fruitKey, PersistentDataType.STRING, ids[index]);
        meta.addEnchant(org.bukkit.enchantments.Enchantment.UNBREAKING, 1, true);
        meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
        item.setItemMeta(meta);
        return item;
    }

    private int indexOf(String id) {
        for (int i = 0; i < ids.length; i++) if (ids[i].equalsIgnoreCase(id.replace('-', '_').replace(' ', '_'))) return i;
        return -1;
    }

    private boolean giveFruit(org.bukkit.command.CommandSender sender, String[] args) {
        if (args.length < 1 || args.length > 2) {
            sender.sendMessage(ChatColor.RED + "Usage: /givefruit <asta|naruto|luffy|goku|sung_jinwoo|gojo> [player]");
            return true;
        }
        int index = indexOf(args[0]);
        if (index < 0) {
            sender.sendMessage(ChatColor.RED + "Unknown fruit character.");
            return true;
        }
        Player target;
        if (args.length == 2) target = Bukkit.getPlayerExact(args[1]);
        else target = sender instanceof Player p ? p : null;
        if (target == null) {
            sender.sendMessage(ChatColor.RED + "Player not found. Console must specify a player.");
            return true;
        }
        target.getInventory().addItem(createFruit(ids[index])).values().forEach(left -> target.getWorld().dropItemNaturally(target.getLocation(), left));
        sender.sendMessage(ChatColor.GREEN + "Gave " + names[index] + " Fruit to " + target.getName() + ".");
        return true;
    }

    @EventHandler
    public void onMenuClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof FruitHolder)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (event.getClickedInventory() != event.getView().getTopInventory()) return;
        ItemStack clicked = event.getCurrentItem();
        if (clicked == null || !clicked.hasItemMeta()) return;
        String id = clicked.getItemMeta().getPersistentDataContainer().get(fruitKey, PersistentDataType.STRING);
        if (id == null) return;
        player.getInventory().addItem(createFruit(id)).values().forEach(left -> player.getWorld().dropItemNaturally(player.getLocation(), left));
        player.sendMessage(ChatColor.GREEN + "You chose " + names[indexOf(id)] + " Fruit!");
        player.closeInventory();
    }

    @EventHandler
    public void onFruitUse(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        ItemStack item = event.getPlayer().getInventory().getItemInMainHand();
        if (!item.hasItemMeta()) return;
        String id = item.getItemMeta().getPersistentDataContainer().get(fruitKey, PersistentDataType.STRING);
        if (id == null) return;
        event.setCancelled(true);
        Player player = event.getPlayer();
        Resources r = resources.computeIfAbsent(player.getUniqueId(), ignored -> new Resources());
        long now = System.currentTimeMillis();
        long ready = cooldowns.getOrDefault(player.getUniqueId(), 0L);
        if (now < ready) {
            player.sendActionBar(Component.text(ChatColor.RED + "Fruit cooldown: " + ((ready - now + 999) / 1000) + "s"));
            return;
        }
        if (r.stamina < 25 || r.mana < 30) {
            player.sendActionBar(Component.text(ChatColor.RED + "Not enough Stamina or Mana!"));
            return;
        }
        r.stamina -= 25;
        r.mana -= 30;
        r.fatigue = Math.min(100, r.fatigue + 20);
        cooldowns.put(player.getUniqueId(), now + 12000L);
        activate(player, id);
    }

    private void activate(Player player, String id) {
        int index = indexOf(id);
        if (index < 0) return;
        var world = player.getWorld();
        var location = player.getLocation();
        switch (id) {
            case "asta" -> {
                player.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH, 160, 1));
                player.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 160, 0));
                world.spawnParticle(Particle.SWEEP_ATTACK, location, 25, 1.5, 1, 1.5, 0.1);
            }
            case "naruto" -> {
                player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 180, 2));
                damageNearby(player, 5, 5);
                world.spawnParticle(Particle.FLAME, location, 50, 2, 1, 2, 0.08);
            }
            case "luffy" -> {
                player.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH, 200, 1));
                player.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 200, 1));
                world.spawnParticle(Particle.CLOUD, location, 55, 2, 1, 2, 0.1);
            }
            case "goku" -> {
                player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 160, 2));
                player.addPotionEffect(new PotionEffect(PotionEffectType.JUMP_BOOST, 160, 2));
                damageNearby(player, 8, 7);
                world.spawnParticle(Particle.ELECTRIC_SPARK, location, 80, 2.5, 1.5, 2.5, 0.2);
            }
            case "sung_jinwoo" -> {
                Vex shadow = world.spawn(location.clone().add(1, 0, 1), Vex.class);
                shadow.setCustomName("Shadow Soldier");
                shadow.setCustomNameVisible(true);
                shadow.setLimitedLifetime(true);
                Bukkit.getScheduler().runTaskLater(plugin, shadow::remove, 200L);
                nearby(player, 16).stream().findFirst().ifPresent(shadow::setTarget);
                
                world.spawnParticle(Particle.PORTAL, location, 70, 2, 1, 2, 0.2);
            }
            case "gojo" -> {
                player.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 200, 2));
                for (LivingEntity target : nearby(player, 7)) target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 100, 4));
                world.spawnParticle(Particle.END_ROD, location, 90, 2, 1.5, 2, 0.12);
            }
        }
        player.playSound(location, Sound.ENTITY_PLAYER_LEVELUP, 1, 1.25f);
        player.sendActionBar(Component.text(ChatColor.AQUA + names[index] + " Fruit activated!"));
    }

    private void damageNearby(Player player, double radius, double damage) {
        for (LivingEntity target : nearby(player, radius)) target.damage(damage, player);
    }

    private java.util.List<LivingEntity> nearby(Player player, double radius) {
        return player.getNearbyEntities(radius, radius, radius).stream()
                .filter(entity -> entity instanceof LivingEntity)
                .map(entity -> (LivingEntity) entity)
                .filter(entity -> entity != player)
                .toList();
    }

    private void updateHud() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            Resources r = resources.computeIfAbsent(player.getUniqueId(), ignored -> new Resources());
            r.stamina = Math.min(100, r.stamina + 1.5);
            r.mana = Math.min(100, r.mana + 1.0);
            r.fatigue = Math.max(0, r.fatigue - 0.5);
            String hud = ChatColor.AQUA + "S " + (int) r.stamina
                    + ChatColor.DARK_GRAY + " | " + ChatColor.LIGHT_PURPLE + "M " + (int) r.mana
                    + ChatColor.DARK_GRAY + " | " + ChatColor.GOLD + "F " + (int) r.fatigue;
            player.sendActionBar(Component.text(hud));
        }
    }

    private static final class FruitHolder implements InventoryHolder {
        private Inventory inventory;
        @Override public Inventory getInventory() { return inventory; }
    }
}
