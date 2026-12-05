package com.cyanduo.animefruitweapons;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.LinkedHashMap;

public final class AnimeFruitWeapons extends JavaPlugin implements Listener {
    private NamespacedKey weaponIdKey;
    private final Map<String, Weapon> weapons = new LinkedHashMap<>();

    private record Weapon(String id, String name, Material material, String description) {}

    @Override
    public void onEnable() {
        weaponIdKey = new NamespacedKey(this, "weapon_id");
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
        add("iron_harpoon", "Iron Harpoon", Material.NETHERITE_SWORD, "A reliable harpoon for pulling foes closer.");
        add("titan_harpoon", "Titan Harpoon", Material.NETHERITE_AXE, "A heavy harpoon forged for titan strength.");
        add("abyssal_void_scythe", "Abyssal Void Scythe", Material.NETHERITE_HOE, "A scythe touched by the endless void.");
        add("solar_flare_greatsword", "Solar Flare Greatsword", Material.NETHERITE_SWORD, "A greatsword burning with solar force.");
        add("stormbringer_warhammer", "Stormbringer Warhammer", Material.NETHERITE_AXE, "A warhammer carrying the storm.");
        add("frostborn_frostblade", "Frostborn Frostblade", Material.NETHERITE_SWORD, "A blade cold enough to freeze the brave.");
        add("bloodmoon_vampire_dagger", "Bloodmoon Vampire Dagger", Material.NETHERITE_SWORD, "A dagger empowered by the blood moon.");
        add("celestial_phantom_bow", "Celestial Phantom Bow", Material.BOW, "A phantom bow with supernatural arrows.");
        add("earthshaker_titan_gauntlet", "Earthshaker Titan Gauntlet", Material.NETHERITE_PICKAXE, "A titan's fist that shakes the earth.");
        add("omega_god_harpoon", "Omega God-Harpoon", Material.MACE, "An ancient harpoon carrying omega power.");
        add("omega_tapro_god_harpoon", "Omega Tapro God-Harpoon", Material.MACE, "The ultimate Tapro harpoon.");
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
    public void onWeaponsMenuClick(InventoryClickEvent event) {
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
            sender.sendMessage(ChatColor.RED + "Unknown weapon ID. Use /giveweapon to see the IDs.");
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
