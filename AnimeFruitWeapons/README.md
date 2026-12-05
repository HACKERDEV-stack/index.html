# AnimeFruitWeapons

Paper 26.2 / Java 25 plugin foundation. This project intentionally uses **vanilla Minecraft item textures only**. It does not add a resource pack, custom textures, CustomModelData, or crafting recipes.

## Current development scope
- Registers 11 named weapons using vanilla Netherite tools, Bow, and Mace materials.
- Adds a /weapons inventory menu; clicking a weapon gives it to the player.
- Adds /giveweapon <weapon-id> [player].
- Tags each item with a PersistentDataContainer ID so later abilities can identify the exact weapon even when several use the same vanilla material.
- Adds hidden Unbreaking glint for the current visual effect.

## Build
Run gradle build with JDK 25. The output JAR is in build/libs/.

## Weapon IDs
iron_harpoon, titan_harpoon, abyssal_void_scythe, solar_flare_greatsword, stormbringer_warhammer, frostborn_frostblade, bloodmoon_vampire_dagger, celestial_phantom_bow, earthshaker_titan_gauntlet, omega_god_harpoon, omega_tapro_god_harpoon.

This is an early development build, not the completed abilities/Anime Fruit plugin. Test on a backed-up Paper 26.2 server before production use.
