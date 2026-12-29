# Soul Wastes

A Fabric mod for Minecraft Java Edition 26.4.1. This alpha implements spirit form, possession and soul extraction from [Endergy’s Soul Wastes](https://www.reddit.com/r/minecraftsuggestions/comments/atnsfs/new_nether_biome_the_soul_wastes_a_fungal_haunted/) and [Spirit Mechanics](https://imgur.com/a/spirit-mechanics-4xxlaDo). The implementation and item sprites are original.

Install Java 25, Fabric Loader 0.20.1 or later, Fabric API 0.170.1+26.4.1 and the mod on the client and server. Use a test world or back up a save before trying the alpha.

**Multiplayer warning** — With PvP enabled, another player can possess your vacated body, use your equipment and take items. The original owner can reclaim it at any time by flying back and right-clicking. Turning off PvP prevents player-to-player possession and scythe extraction.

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
3. Right-click the zombie to take control. Hold attack to mine with its hand or equipped tool. Undead and non-marker armor stands start without a soul. Sneak and right-click to leave a host, even with empty hands.
4. Fly back and right-click your own body. You get your inventory and ordinary movement back. This also ejects an invader.

## Survival rules

- Zombies lose track of you as soon as you become a free spirit. They can still attack the body you left behind, even when you fly away.
- Blue hearts show the health shared with your original body. Red flashes mean damage reached your body. White flashes mean damage reached your soul. A Soul Scythe can hurt a free spirit.
- The row of little ghosts measures preservation. It lasts about two minutes beside your body at 20 TPS and drains faster every 16 blocks. An occupied host restores it. An amulet worn on your original body's head pauses it. At zero, the spirit takes wither damage.
- On death the original body drops the gear and the spirit drops experience, subject to the usual game rules. While possessing a host, your health protects that host. If you die, the host is freed.
- A fatal hit while wearing the amulet in physical form consumes it. You have about 20 seconds before withering starts. Fly to safety. The final death leaves a fire-resistant Soul Casing there. Pick it up and use it to unpack your gear. Normal inventory retention rules still apply.
- Physical forms and items are server-owned. Disconnecting returns a living spirit to its body. Disconnecting during the amulet's final flight ends that flight. Portals are disabled during possession and free flight.

## The Soul Scythe

Land four successful melee hits on any combination of targets. Each hit raises the pitch of the cue and fills the red handle. Each scythe keeps its own charge until you spend it. You can put a partially or fully charged scythe away, leave your body or log out between hits. The next strike on an eligible target ejects its spirit. Charge on something tough before trying this on a chicken.

A mob's spirit flies back and evicts an invader. Strike the loose spirit with the scythe to leave a permanently vacant, motionless body. Killing the original body leaves the spirit to fade. A player's soul and body always live or die together.

## Hosts and bottled souls

| Host | Controls and limits |
| --- | --- |
| Chicken | Low gravity, no fall damage, weak attacks |
| Zombie | Normal mining rules, reduced speed and melee reach, vulnerable to daylight |
| Skeleton, pillager, piglin or another equipped mob | Attack, mine and use the host’s gear with the usual controls |
| Villager | Building and mining with the villager's smaller inventory |
| Armor stand | Hop to move |
| Ghast or blaze | Fly and right-click to fire, three-second cooldown |
| Evoker | Right-click for a line of fangs, four-second cooldown |
| Other eligible mobs | Basic movement and attacks, flight for selected airborne mobs |
| Another player | Borrow the body's actual inventory. Two players can swap bodies. |

A host’s main-hand stack appears in the hotbar slot selected when you enter. Scroll back to that slot to use it. Its offhand and armor fill the usual slots. Gear returns to the host when you leave, including any wear or changes you made. Your own items stay with your body. Equipped mobs have one hotbar stack plus their offhand and armor. Villagers also keep their storage. Animal armor and saddles stay on the animal.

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

This alpha focuses on the spirit loop. World generation, Rippers, decorative fruit blocks, custom lost-soul models and exhaustive species-specific abilities remain future work. Loose mob souls use a translucent model of the species. Released bottled souls use allay models. Possession uses a scaled player collision box. Mob inventories use ordinary player slots and excess stacks drop nearby. Lost-soul personalities last while the host stays loaded. Try swapping bodies on a private test server before enabling this on a shared world.

With JDK 25 on your path, run the wrapper from the project root. On Windows use `gradlew.bat` in place of `./gradlew`.

```sh
./gradlew build
./gradlew runGameTest
./gradlew runClientGameTest
```

The installable JAR is in `build/libs/`. GameTests are in a separate source set and are excluded from the mod JAR. The client test needs a working graphics backend.
