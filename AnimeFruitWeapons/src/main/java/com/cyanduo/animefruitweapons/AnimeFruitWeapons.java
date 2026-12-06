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
    private final Map<String, Integer> abilityCycles = new HashMap<>();
    private final Set<UUID> activeUltimates = new HashSet<>();
    private final Map<UUID, List<ItemStack>> ultimateDrops = new HashMap<>();
    private final Set<UUID> pendingIronBeam = new HashSet<>();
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
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            for (Player online : Bukkit.getOnlinePlayers()) {
                boolean god = "omega_god_harpoon".equals(heldWeapon(online));
                if (god && online.getGameMode() != org.bukkit.GameMode.CREATIVE && online.getGameMode() != org.bukkit.GameMode.SPECTATOR) {
                    online.setAllowFlight(true);
                    fallProtection.add(online.getUniqueId());
                } else if (!god && !activeFlight.contains(online.getUniqueId()) && online.getGameMode() != org.bukkit.GameMode.CREATIVE && online.getGameMode() != org.bukkit.GameMode.SPECTATOR) {
                    online.setAllowFlight(false);
                    if (online.isOnGround()) fallProtection.remove(online.getUniqueId());
                }
            }
        }, 1L, 10L);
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
        if (id == null) return;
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

    private void activateAbility(Player p, String id) {
        String cycle = p.getUniqueId() + ":" + id;
        int phase = abilityCycles.merge(cycle, 1, Integer::sum) - 1;
        Location at = p.getLocation();
        switch (id) {
            case "iron_harpoon" -> { if (phase % 2 == 0) pullAndHit(p, 9, 5); else soulDrain(p, 9); }
            case "titan_harpoon" -> { if (phase % 3 == 0) pullAndHit(p, 30, 6); else if (phase % 3 == 1) multiHit(p, 30, 5, 7); else chainFreeze(p, 18, 100); }
            case "abyssal_void_scythe" -> { if (phase % 2 == 0) beamSlash(p, 20, 12, Particle.PORTAL); else backstab(p); }
            case "solar_flare_greatsword" -> { if (phase % 2 == 0) beamSlash(p, 28, 10, Particle.FLAME); else magmaRing(p); }
            case "stormbringer_warhammer" -> { if (phase % 2 == 0) lightning(p, 10); else tornado(p); }
            case "frostborn_frostblade" -> { if (phase % 2 == 0) chainFreeze(p, 15, 100); else iceBarrage(p); }
            case "bloodmoon_vampire_dagger" -> { if (phase % 2 == 0) bloodDash(p); else bloodEclipse(p); }
            case "celestial_phantom_bow" -> { if (phase % 2 == 0) starfall(p); else phantom(p); }
            case "earthshaker_titan_gauntlet" -> { if (phase % 2 == 0) meteor(p); else gravity(p); }
            case "omega_god_harpoon" -> { if (phase % 2 == 0) omni(p); else singularity(p); }
            case "omega_tapro_god_harpoon" -> shockwave(p, 12, 14);
        }
        p.sendActionBar(Component.text(ChatColor.AQUA + "Ability " + (phase + 1) + " activated"));
    }

    private List<LivingEntity> foes(Player p, double r) {
        return p.getNearbyEntities(r,r,r).stream().filter(e -> e instanceof LivingEntity && e != p).map(e -> (LivingEntity)e).toList();
    }
    private void pullAndHit(Player p,double r,double damage) {
        for(LivingEntity t:foes(p,r)){Vector v=p.getLocation().toVector().subtract(t.getLocation().toVector()).normalize().multiply(1.8).setY(.45);t.setVelocity(v);t.damage(damage,p);}
        p.getWorld().spawnParticle(Particle.CRIT,p.getLocation(),55,2,1,2,.15);
    }
    private void soulDrain(Player p,double r) {
        for(LivingEntity t:foes(p,r)){t.setHealth(Math.min(6,t.getHealth()));t.addPotionEffect(new PotionEffect(PotionEffectType.WITHER,60,1));}
        p.getWorld().spawnParticle(Particle.END_ROD,p.getLocation().add(0,12,0),100,3,6,3,.1);
    }
    private void multiHit(Player p,double r,int count,double damage) {
        List<LivingEntity> ts=foes(p,r);for(int i=0;i<Math.min(count,ts.size());i++){LivingEntity t=ts.get(i);t.damage(damage,p);t.getWorld().spawnParticle(Particle.CRIT,t.getLocation(),12,.3,.3,.3,.1);}
    }
    private void chainFreeze(Player p,double r,int ticks) {
        for(LivingEntity t:foes(p,r)){t.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS,ticks,10));t.addPotionEffect(new PotionEffect(PotionEffectType.JUMP_BOOST,ticks,128));t.setVelocity(new Vector(0,0,0));t.getWorld().spawnParticle(Particle.CRIMSON_SPORE,t.getLocation().add(0,1,0),35,.5,.8,.5,.02);}
    }
    private void beamSlash(Player p,double range,double damage,Particle particle) {
        Location eye=p.getEyeLocation();Vector dir=eye.getDirection().normalize();
        for(int i=1;i<=range;i++){Location q=eye.clone().add(dir.clone().multiply(i));p.getWorld().spawnParticle(particle,q,7,.15,.15,.15,.02);
            for(LivingEntity t:q.getWorld().getNearbyEntities(q,1.3,1.3,1.3).stream().filter(e->e instanceof LivingEntity&&e!=p).map(e->(LivingEntity)e).toList())t.damage(damage,p);}
    }
    private void backstab(Player p) {
        LivingEntity t=foes(p,18).stream().findFirst().orElse(null);if(t==null)return;
        Location behind=t.getLocation().subtract(t.getLocation().getDirection().normalize().multiply(1.5));p.teleport(behind);t.damage(16,p);
    }
    private void magmaRing(Player p) {for(LivingEntity t:foes(p,12)){t.setFireTicks(140);t.damage(8,p);t.setVelocity(t.getLocation().toVector().subtract(p.getLocation().toVector()).normalize().multiply(1.7).setY(.7));}p.getWorld().spawnParticle(Particle.FLAME,p.getLocation(),140,6,.4,6,.08);}
    private void lightning(Player p,int n) {List<LivingEntity> ts=foes(p,12);for(int i=0;i<Math.min(n,ts.size());i++){LivingEntity t=ts.get(i);t.getWorld().strikeLightningEffect(t.getLocation());t.damage(9,p);}}
    private void tornado(Player p) {for(LivingEntity t:foes(p,15)){t.setVelocity(new Vector(0,2.2,0));t.damage(6,p);}p.getWorld().spawnParticle(Particle.CLOUD,p.getLocation(),120,4,2,4,.2);}
    private void iceBarrage(Player p) {multiHit(p,18,15,7);for(LivingEntity t:foes(p,18))t.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS,100,3));p.getWorld().spawnParticle(Particle.SNOWFLAKE,p.getLocation(),100,4,2,4,.1);}
    private void bloodDash(Player p) {Vector d=p.getLocation().getDirection().normalize();for(int i=0;i<6;i++){Location l=p.getLocation().add(d.clone().multiply(1.1));p.teleport(l);for(LivingEntity t:foes(p,2)){double heal=Math.min(6,t.getHealth())*.5;t.damage(8,p);p.setHealth(Math.min(p.getMaxHealth(),p.getHealth()+heal));}}}
    private void bloodEclipse(Player p) {for(LivingEntity t:foes(p,12)){double drain=Math.min(5,t.getHealth());t.damage(drain,p);t.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS,100,8));p.setHealth(Math.min(p.getMaxHealth()+10,p.getHealth()+drain));}p.getWorld().spawnParticle(Particle.DRIPPING_LAVA,p.getLocation(),100,5,2,5,.02);}
    private void starfall(Player p) {List<LivingEntity> ts=foes(p,30);if(ts.isEmpty())return;for(int i=0;i<15;i++){LivingEntity t=ts.get(i%ts.size());Location spawn=t.getLocation().clone().add((Math.random()-.5)*6,18,(Math.random()-.5)*6);Vector v=t.getEyeLocation().toVector().subtract(spawn.toVector()).normalize().multiply(2);org.bukkit.entity.Arrow ar=p.getWorld().spawnArrow(spawn,v,2f,0);ar.setShooter(p);ar.setDamage(6);}}
    private void phantom(Player p) {p.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY,60,0));p.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE,60,10));}
    private void meteor(Player p) {Location q=p.getEyeLocation().add(p.getLocation().getDirection().normalize().multiply(10));p.getWorld().createExplosion(q,2.5f,false,false,p);for(LivingEntity t:foes(p,18))t.damage(14,p);}
    private void gravity(Player p) {for(LivingEntity t:foes(p,20)){t.setVelocity(new Vector(0,-2.5,0));t.damage(12,p);}p.getWorld().spawnParticle(Particle.EXPLOSION,p.getLocation(),4);}
    private void omni(Player p) {pullAndHit(p,25,5);multiHit(p,25,5,8);beamSlash(p,20,9,Particle.FLAME);chainFreeze(p,20,60);starfall(p);}
    private void singularity(Player p) {for(LivingEntity t:foes(p,35)){t.setVelocity(p.getLocation().toVector().subtract(t.getLocation().toVector()).normalize().multiply(2.2));t.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS,100,8));t.getWorld().strikeLightningEffect(t.getLocation());t.damage(16,p);}p.getWorld().createExplosion(p.getLocation(),3,false,false,p);}
    private void shockwave(Player p,double r,double damage) {for(LivingEntity t:foes(p,r)){t.damage(damage,p);t.setVelocity(t.getLocation().toVector().subtract(p.getLocation().toVector()).normalize().multiply(1.8).setY(1));}p.getWorld().spawnParticle(Particle.END_ROD,p.getLocation(),100,5,2,5,.1);}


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
        if (id.equals("iron_harpoon")) {
            for (LivingEntity target : player.getNearbyEntities(radius,radius,radius).stream()
                    .filter(e -> e instanceof LivingEntity && e != player).map(e -> (LivingEntity)e).toList()) {
                if (target instanceof Player) target.setHealth(Math.min(6.0,target.getHealth()));
                else target.setHealth(Math.min(6.0,target.getHealth()));
            }
            pendingIronBeam.add(player.getUniqueId());
            player.sendMessage(ChatColor.RED+"SOUL DRAIN! Beam charging — don't let anyone touch you!");
            player.getWorld().spawnParticle(Particle.END_ROD,center.clone().add(0,16,0),160,3,7,3,.12);
            Bukkit.getScheduler().runTaskLater(this,()->{
                UUID uuid=player.getUniqueId();
                if(!pendingIronBeam.remove(uuid))return;
                boolean touched=player.getNearbyEntities(1.15,1.15,1.15).stream().anyMatch(e->e instanceof LivingEntity && e!=player);
                if(touched){player.sendMessage(ChatColor.RED+"SKY BEAM CANCELLED — someone touched you!");return;}
                startUltimateLoot(player);
                for(LivingEntity target:player.getNearbyEntities(radius,radius,radius).stream()
                        .filter(e->e instanceof LivingEntity&&e!=player).map(e->(LivingEntity)e).toList())target.damage(1000,player);
                finishUltimateLoot(player);
            },40L);
            return;
        }
        startUltimateLoot(player);
        List<LivingEntity> targets = player.getNearbyEntities(radius,radius,radius).stream()
                .filter(e -> e instanceof LivingEntity && e != player)
                .map(e -> (LivingEntity)e).toList();
        for (LivingEntity target : targets) {
            if (id.equals("titan_harpoon")) {
                target.damage(1000.0, player);
            } else {
                Vector pull = center.toVector().subtract(target.getLocation().toVector()).normalize().multiply(2.5);
                target.setVelocity(pull);
                target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 100, 10));
                if (target instanceof Player victim) {
                    victim.setHealth(Math.min(2.0, victim.getHealth()));
                    victim.getInventory().remove(Material.TOTEM_OF_UNDYING);
                    if (victim.getInventory().getItemInOffHand().getType() == Material.TOTEM_OF_UNDYING)
                        victim.getInventory().setItemInOffHand(new ItemStack(Material.AIR));
                    if (victim.getInventory().getItemInMainHand().getType() == Material.TOTEM_OF_UNDYING)
                        victim.getInventory().setItemInMainHand(new ItemStack(Material.AIR));
                }
                target.getWorld().spawnParticle(Particle.CRIMSON_SPORE,target.getLocation().add(0,1,0),45,.5,1,.5,.04);
                target.getWorld().spawnParticle(Particle.END_ROD,target.getLocation().add(0,18,0),70,.8,5,.8,.12);
                target.damage(1000.0, player);
            }
        }
        player.getWorld().spawnParticle(Particle.END_ROD, center, 180, radius/3, 4, radius/3, 0.2);
        player.getWorld().playSound(center, Sound.ENTITY_WARDEN_SONIC_BOOM, 2f, 0.55f);
        player.sendMessage(ChatColor.LIGHT_PURPLE + "ULTIMATE ACTIVATED!");
        finishUltimateLoot(player);
    }

    private void startUltimateLoot(Player player) {
        activeUltimates.add(player.getUniqueId());
        ultimateDrops.put(player.getUniqueId(),new ArrayList<>());
    }

    private void finishUltimateLoot(Player player) {
        Bukkit.getScheduler().runTaskLater(this,()->{
            UUID id=player.getUniqueId();
            activeUltimates.remove(id);
            List<ItemStack> drops=ultimateDrops.remove(id);
            if(drops==null||drops.isEmpty()||!player.isOnline())return;
            ItemStack box=new ItemStack(Material.SHULKER_BOX);
            org.bukkit.inventory.meta.BlockStateMeta meta=(org.bukkit.inventory.meta.BlockStateMeta)box.getItemMeta();
            org.bukkit.block.ShulkerBox state=(org.bukkit.block.ShulkerBox)meta.getBlockState();
            Map<Integer,ItemStack> overflow=state.getInventory().addItem(drops.toArray(new ItemStack[0]));
            meta.setBlockState(state);
            meta.displayName(Component.text(ChatColor.LIGHT_PURPLE+"God Shulker Box"));
            box.setItemMeta(meta);
            Map<Integer,ItemStack> leftovers=player.getInventory().addItem(box);
            leftovers.values().forEach(item->player.getWorld().dropItemNaturally(player.getLocation(),item));
            overflow.values().forEach(item->player.getInventory().addItem(item).values().forEach(extra->player.getWorld().dropItemNaturally(player.getLocation(),extra)));
            player.sendMessage(ChatColor.GOLD+"Ultimate loot stored in your God Shulker Box!");
        },3L);
    }

    @EventHandler
    public void onIronBeamInterrupted(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        if (pendingIronBeam.remove(player.getUniqueId())) {
            player.sendMessage(ChatColor.RED+"SKY BEAM CANCELLED — you were hit!");
        }
    }

    @EventHandler
    public void onIronBeamTouched(PlayerMoveEvent event) {
        Player player=event.getPlayer();
        if(!pendingIronBeam.contains(player.getUniqueId()))return;
        boolean touched=player.getNearbyEntities(1.15,1.15,1.15).stream().anyMatch(e->e instanceof LivingEntity&&e!=player);
        if(touched&&pendingIronBeam.remove(player.getUniqueId()))player.sendMessage(ChatColor.RED+"SKY BEAM CANCELLED — someone touched you!");
    }

    @EventHandler
    public void onUltimateKillLootVacuum(EntityDeathEvent event) {
        Player killer = event.getEntity().getKiller();
        if (killer == null) return;
        if (activeUltimates.contains(killer.getUniqueId())) {
            ultimateDrops.computeIfAbsent(killer.getUniqueId(),k->new ArrayList<>()).addAll(event.getDrops().stream().map(ItemStack::clone).toList());
            event.getDrops().clear();
            event.setDroppedExp(0);
            return;
        }
        if (!"omega_tapro_god_harpoon".equals(heldWeapon(killer))) return;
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
    public void onScytheSoulHarvest(EntityDeathEvent event) {
        Player killer = event.getEntity().getKiller();
        if (killer == null || !"abyssal_void_scythe".equals(heldWeapon(killer))) return;
        killer.setHealth(Math.min(killer.getMaxHealth(), killer.getHealth() + 6.0));
        killer.getWorld().spawnParticle(Particle.SOUL, killer.getLocation().add(0,1,0), 30, .5,.6,.5,.05);
        killer.playSound(killer.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, .8f, 1.4f);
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