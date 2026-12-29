# Soul Wastes

A Fabric mod for Minecraft Java Edition 26.4.1. This alpha implements five block families, spirit form, possession and soul extraction from [Endergy’s Soul Wastes](https://www.reddit.com/r/minecraftsuggestions/comments/atnsfs/new_nether_biome_the_soul_wastes_a_fungal_haunted/) and [Spirit Mechanics](https://imgur.com/a/spirit-mechanics-4xxlaDo). The implementation and item sprites are original.

Install Java 25, Fabric Loader 0.20.1 or later, Fabric API 0.170.1+26.4.1 and the mod on the client and server. Use a test world or back up a save before trying the alpha.

**Multiplayer warning** — With PvP enabled, another player can possess your vacated body, use your equipment and take items. The invader can keep playing in it indefinitely, even while the owner is offline. The displaced owner can fly to the invader as a free spirit and right-click to reclaim the body. Turning off PvP prevents player-to-player possession and scythe extraction.

## New blocks in alpha.5

The new terrain features appear in **newly generated Soul Sand Valley chunks** until the Soul Wastes has a biome of its own. Existing chunks and fortress loot chests stay as they were. Use `/locate biome minecraft:soul_sand_valley` in the Nether to find a valley.

### [Spoul Shrooms](https://imgur.com/a/DYLlYO5)

Look for small fungi, two-block clusters, giant shrooms and shelves on cliff faces. Bone meal turns a small shroom into a pair. On soul sand, possessed soul sand or soul soil, use any bottled soul on either form to grow a giant. Leave a clear space seven blocks wide and eight blocks tall. The soul is the sacrifice and you keep the bottle. If there isn't enough room the bottle stays full.

- Right-click a glowing vine under a cap to harvest a Spoul Fruit. That vine regrows fruit over time while the cap remains in place.
- Shears collect a vine. Planted vines are decorative, even when attached to a cap.
- Eat the fruit to leave your body, or sneak and use it on a floor or ceiling to place a light. Removing its support leaves it floating. The earlier fruit recipe is still available.
- Giant shrooms yield `spoul_stem` and `spoul_cap` for building.

### [Soul Sandstone](https://imgur.com/a/dbEYkEQ)

Soul Sandstone appears beneath soul sand and in walkable surface patches. Four soul sand in a square craft one Soul Sandstone. Smelt it for smooth stone, craft four in a square for cut stone or stack two regular slabs for the chiseled face. Use a crafting table or stonecutter for slabs, stairs and walls. Cut stone has a slab variant. Smooth stone has slabs and stairs.

### [Soul Glass](https://imgur.com/a/xc8u2Fw)

Smelt soul sand to make Soul Glass. Recover it with Silk Touch.

- A window hides entities whose center is behind Soul Glass from your camera's perspective. You can still see blocks behind it. A piece anywhere above a beacon in its beam column hides the beam and preserves the effects.
- Walk straight into a single layer or hold sneak on top of it to pass through. Leave enough space for your body on the other side.
- Against two layers, keep pressing to build momentum and release to launch backwards. For a vertical launch, stand on a two-layer floor, hold sneak and release. The charge caps after about two seconds. Ordinary solid blocks in the path prevent passage.

### [Possessed Soul Sand](https://imgur.com/a/tOrXBUc)

Use any bottled soul on ordinary soul sand, or combine them in a crafting grid. The bottle is returned. Watch for moving faces and listen for whispers in natural patches.

Standing on the block slows you and transfers up to four XP points every five ticks. Each block holds 1,395 points, the cost of levels 0 through 30. The eyes brighten as it fills. Stored XP survives a reload. Mining the block releases the XP as orbs and yields ordinary soul sand, even with Silk Touch. Creative players and free spirits do not deposit XP.

### [Cursed Chests](https://imgur.com/a/NVh1wIf)

New Nether fortress loot chests use Cursed Chests and keep their fortress loot. To craft one, put a chest in the center, redstone dust above it and Soul Sandstone below it. Fill the two side columns with six nether brick items.

Redstone power turns the trim red, locks both halves and closes open menus. Remove power to open the chest again. Hoppers, comparators and breaking the chest still work. This is a redstone puzzle mechanism, with no protection against theft by mining.

## First walk outside your body

For a quick test, start in Survival with cheats enabled. The items also appear under Tools & Utilities in Creative.

```mcfunction
/give @s soulwastes:spoul_fruit 4
/give @s soulwastes:soul_scythe
/give @s soulwastes:amulet_of_preservation
/summon minecraft:zombie ~2 ~ ~ {NoAI:1b}
```

1. Eat a Spoul Fruit. Your body stays behind wearing your gear. Fly with the usual movement, jump and sneak keys. You cannot mine, fight, collect items or use ordinary blocks while disembodied.
2. Keep pressing forward into a thin wall or hold sneak against a floor. A clear exit through one layer lets you phase across. A second layer, bedrock, obsidian, crying obsidian or a barrier blocks passage.
3. Right-click the zombie to take control. Hold attack to mine with its hand or equipped tool. Undead and non-marker armor stands start without a soul. Press **V** to leave a host. Rebind “Leave possessed body” under Controls. Sneak and right-click work normally while building.
4. Fly back and right-click your own body. You get your inventory and ordinary movement back. This also ejects an invader.

## Survival rules

- Zombies lose track of you as soon as you become a free spirit. They can still attack the body you left behind, even when you fly away.
- Blue hearts show the health shared with your original body. Red flashes mean damage reached your body. White flashes mean damage reached your soul. A Soul Scythe can hurt a free spirit.
- The row of little ghosts measures preservation. It lasts about two minutes beside your body at 20 TPS and drains faster every 16 blocks. An occupied host restores it. An amulet worn on your original body's head pauses it. At zero, the spirit takes wither damage.
- On death the original body drops the gear and the spirit drops experience, subject to the usual game rules. While possessing a host, your health protects that host. If you die, the host is freed.
- A fatal hit while wearing the amulet in physical form consumes it. You have about 20 seconds before withering starts. Fly to safety. The final death leaves a fire-resistant Soul Casing there. Pick it up and use it to unpack your gear. Normal inventory retention rules still apply.
- Travel through portals and save or disconnect while possessing a body. You resume as that host. Your own empty body stays vulnerable in its original dimension while you play. Its display is removed while you are offline. Disconnecting during the amulet's final flight still ends that flight.

## The Soul Scythe

Land four successful melee hits on any combination of targets. Each hit raises the pitch of the cue and fills the red handle. Each scythe keeps its own charge until you spend it. You can put a partially or fully charged scythe away, leave your body or log out between hits. The next strike on an eligible target ejects its spirit. Charge on something tough before trying this on a chicken.

A mob's spirit flies back and evicts an invader. Disconnecting while the spirit is still pursuing you lets it reclaim its body. Strike the loose spirit with the scythe to leave a permanently vacant, motionless body. Killing the original body leaves the spirit to fade. A charged strike against a player controlling a host ejects them, leaving the inventory with that host.

### Borrowing another player's body

An invader uses the body's appearance and full inventory. Each player's account, name, permissions, experience, advancements and Ender Chest remain their own. There is no timer or permanent lock. You can leave voluntarily, die, get ejected by a charged scythe or lose the body to its returning owner. You can travel with the body while the owner controls a different host.

If the displaced owner dies, the invader keeps playing. When the invader eventually leaves a body whose owner has died, its contents drop there. If the owner is alive but offline, the vacated body and its contents wait at that location until they return.

## Hosts and bottled souls

| Host | Controls and limits |
| --- | --- |
| Chicken | Low gravity, no fall damage, weak attacks |
| Zombie | Normal mining rules, reduced speed and melee reach, vulnerable to daylight |
| Skeleton, pillager, piglin or another equipped mob | Attack, mine and use the host’s gear with the usual controls |
| Villager | Full inventory including items from the villager’s storage |
| Armor stand | Hop to move |
| Ghast or blaze | Fly and right-click to fire, three-second cooldown |
| Evoker | Right-click the air with both hands empty for a line of fangs, four-second cooldown |
| Other eligible mobs | Basic movement and attacks, flight for selected airborne mobs |
| Another player | Borrow the body's actual inventory. Two players can swap bodies. |

Hosts with hands can use all nine hotbar slots, 27 backpack slots, armor, offhand, crafting and containers. When you leave, the selected stack becomes the mob’s main-hand item. Other stacks stay with the mob and return when you possess it again. Killing a vacant mob drops its extra inventory. Animal armor and saddles stay on the animal.

Hold use to draw a skeleton’s bow. Hold use to load a pillager’s or piglin’s crossbow, then use it again to fire. Real ammunition takes priority. When the host can normally fire that weapon without arrows, you can too. These extra arrows cannot be picked up. For a host with a special ability, empty both hands to use the ability.

Use a bottled soul on a vacant host, or release it into the air. Released souls look for nearby empty hosts, including player bodies. Undead require direct application. A glass bottle catches a released soul. An occupying lost soul absorbs 12 damage before the host becomes vulnerable.

Kind souls wander. Neutral souls retaliate. Angry souls attack nearby creatures. Timid souls flee. Teasing souls follow and make noise. Try releasing a neutral soul before eating a fruit to guard your body.

## Temporary crafting recipes

These recipes make the mechanics available before the biome, Ripper and natural soul spawns exist. Each slash separates a crafting row. A dot means an empty slot.

| Output | Pattern | Ingredients |
| --- | --- | --- |
| Two Spoul Fruit | `FS` | F crimson fungus, S soul sand |
| Soul Scythe | `IIE / .S. / S..` | I iron ingot, E echo shard, S stick |
| Amulet of Preservation | `G.G / GEG / .G.` | G gold ingot, E echo shard |
| Bottled soul | `D / S / B` | D dye, S soul soil, B glass bottle |

Lime makes kind, cyan neutral, red angry, purple timid and yellow teasing.

## Scope and testing

A standalone biome, new structures, Rippers, custom lost-soul models and exhaustive species-specific abilities remain future work. Loose mob souls use a translucent model of the species. Released bottled souls use allay models. Possession uses one scaled player collision box. The client draws the host model on that player. Some species-specific animations and first-person hand models still use player behavior. Lost-soul personalities last while the host stays loaded. Try swapping bodies on a private test server before enabling this on a shared world.

With JDK 25 on your path, run the wrapper from the project root. On Windows use `gradlew.bat` in place of `./gradlew`.

```sh
./gradlew build
./gradlew runGameTest
./gradlew runClientGameTest
```

The installable JAR is in `build/libs/`. GameTests are in a separate source set and are excluded from the mod JAR. The client test needs a working graphics backend.
