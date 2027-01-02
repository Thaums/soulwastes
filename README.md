# Soul Wastes

A Fabric mod for Minecraft Java Edition 26.4.1 based on [Endergy’s Soul Wastes](https://www.reddit.com/r/minecraftsuggestions/comments/atnsfs/new_nether_biome_the_soul_wastes_a_fungal_haunted/) and [Spirit Mechanics](https://imgur.com/a/spirit-mechanics-4xxlaDo). Explore a haunted Nether biome, descend into its ruins, collect souls and possess creatures. The mod includes [Soul Sandstone](https://imgur.com/a/dbEYkEQ) textures reconstructed from Endergy’s screenshots.

Install Java 25, Fabric Loader 0.20.1 or later, Fabric API 0.170.1+26.4.1 and the mod on the client and server. Use a test world or back up a save before trying the alpha.

**Multiplayer warning** — With PvP enabled, another player can possess your vacated body, use your equipment and take items. The invader can keep playing in it indefinitely, even while the owner is offline. The displaced owner can fly to the invader as a free spirit and right-click to reclaim the body. Turning off PvP prevents player-to-player possession and soul extraction by scythes or claws.

While a **player** controls a mob or a stolen body, ordinary attacks damage that player through the equipped armor. The displaced owner keeps their own health. Punching an occupied body as a free spirit expels a Lost Soul or maggot without hurting the host. A charged scythe can eject a player in PvP.

## The royal catacombs

**Alpha.119** keeps the nine sealed roofs of the Queen’s Ward and the Regent’s Grand Burial Shaft below the lava surface in newly generated catacombs. Existing catacombs keep their original elevation, including any sections that have yet to generate.

New catacombs span **173 × 173 blocks**. The entrance and the Regent’s Grand Burial Shaft each generate on a random side of the Queen’s sanctum. All 16 combinations are possible, including both on the same side. The stairs descend to the upper gallery 32 blocks to either side of its midpoint. The Queen occupies the middle of nine great chambers, surrounded by three to five floors of crypts. Each floor takes a different route through the burial shafts. The highest and lowest floors carry the long Ripper patrols.

**Alpha.101** gives the Regent a four-armed version of the Ripper’s claw sweep. It spreads all four hooks as it closes in and holds them until it can see you in the attack’s reach and arc. Each swish gives you four ticks to dodge. The Regent can follow you between cuts, even in permanent rage, but commits to one direction during each swing.

**Alpha.100** separates the Ripper’s lunge from its claw sweep. It spreads both hooks while closing and holds them ready until it can see its target within 2.6 blocks. The sweep sound marks the start of the cut. You have four ticks to get out of reach, slip behind the Ripper or break line of sight before the hooks cross.

**Alpha.99** uses Minecraft’s sweeping attack sound for claw swings. Rippers use the normal pitch. The Regent’s upper claws play at 0.85× and the lower pair at 0.90×, including during possession. The sound follows your resource pack and uses Minecraft’s sweep subtitle.

**Alpha.98** replaces the claw sounds with four softer rushes of air. Each swing varies slightly in pitch, keeping the upper claws deeper than the lower pair. The timing of the attacks is unchanged.

**Alpha.97** adds three positional claw swishes. The Regent’s upper claws sound heavier than the lower pair. Each cut in a flurry makes its own sound, even if you dodge. During a frenzy, nearby swings blend into a single swish and the small movements on patrol stay silent. Ordinary Rippers and players using bare claws get the same sounds. Turn on subtitles to see “Claws swish”.

**Alpha.96** gives the Regent a four-arm frenzy. At **40% health** it roars once and throws all four hooks into motion. Each has its own rhythm. As it pursues a target the frenzy comes in bursts, leaving the attacking arms free to signal a strike. The Regent stays enraged after losing its target, but on patrol it only flexes its claws. A stun stops the flailing, and a captive still rests in the lower arms.

Red-eyed Rippers now shriek when chasing exposed souls. Listen for two variations of the call within 24 blocks. A sustained chase can draw another call after 3.4 to 4.5 seconds. A successful soul rip plays its impact first.

**Alpha.95** makes Rippers throw up their claws when startled. When their eyes turn red, they twist at the shoulders and lash out with alternating hooks. Their attack timing is unchanged.

Disembodied players, loose spirits, Lost Souls and Soul Maggots pass over tripwires and pressure plates without triggering them. Occupied bodies can still set off traps. While you possess an undead host, hunger and saturation stay put and starvation stops. You keep your existing food level and can still heal naturally if well fed. This applies to Draugr, Spoul Ghouls and every host tagged `minecraft:undead`.

**Alpha.94** changes how flying mobs handle walls. Lost Souls, Soul Maggots, all Rippers, the Regent, both Collectors and the Queen now check for a clear route when they get stuck. Touching a wall no longer makes them climb. They can still fly up to a ledge or descend under an arch. A fleeing Lost Soul can still pass through blocks.

**Alpha.93** lets maggot-possessed Marksdraugr cover their full 24-block targeting range with a bow or crossbow. They hold the high ground, edge forward for a steep shot and ignore bells they would have to leave their perch to reach. Breaking sight still interrupts a shot.

**Alpha.92** stops random mob spawns inside a catacomb while its Queen lives. The original garrison, spawners, trap ambushes and hatching larvae still work. Defeating her restores normal spawning in that catacomb, even after reloading the world. If you killed her in an older version, visit the center so the server can check the entire ward for her.

Player cloaks now hinge at the back of the armor and follow Minecraft’s cape movement while you sprint, turn, jump and crouch. This includes both Ripper cloaks, the Regent’s Mantle and both Collector robes.

**Alpha.91** brings in Minecraft’s Ender Dragon battle music when you enter the Queen’s Ward while the Queen is alive. It crossfades with the current song over two seconds. Leaving the ward or killing the Queen reverses the fade. If the original song ends during your visit, its music event starts again as you leave. Each player hears the change independently.

Soul Maggots in the outer crypts explore the corridors at different heights above the floor. A Noble Ripper’s wrist hoops swing freely, and its claws no longer pick up stray gold from the cloak texture.

**Alpha.85** lowers the foundations in all nine chambers of newly generated Queen’s Wards. The beds of weathered bones run two or three blocks deep. Uneven banks of gold coins cover them, at least two blocks thick even at the lowest point. Phantasmal eggs cling to the new surface. Look for ruby-eyed golden skulls in the wall niches. The smaller skulls in the gilded ossuaries have hollow sockets.

Each chamber holds eight slumped nobles with Ceremonial Gold Swords and three marksmen on the ledges. Starting in **Alpha.86**, two of the eight nobles in each new chamber wear cosmetic crowns. Seated nobles turn their curved ceremonial blades inward and rest the tips on the floor in front of their feet. Marksmen carry bows or crossbows, arrows and a ceremonial sidearm. Their quivers and the nobles’ robes and jewelry stay with the body during possession. These ornaments leave all four armor slots free and give no armor bonus.

**Alpha.89** adds one **Noble Ripper** to each of the nine chambers in newly generated Queen’s Wards. Its Noble Ripper Cloak occupies the chest slot and can also be worn by humanoids.

In **Alpha.90**, Noble Rippers switch claws, rake the gold, bend low for a closer look and sometimes turn a coin over before putting it back. The gold loops on their wrists swing as they move. Existing nobles get these animations too. Inspecting coins leaves the pile intact.

Nobles ignore passing players, free spirits, ordinary noises and patrol alarms. Hitting one provokes that Noble against the attacker, including the shooter of an arrow. Other Nobles keep searching the gold. You can inspect a chest or a closed sarcophagus, put items in it or stop mining partway through a block. Finishing a break on a coin pile or other gold block, taking loot or breaking a container with loot in it alerts nobles within 24 blocks. The block tag `soulwastes:ward_treasure` lists the protected gold. Each noble remembers the thief for 20 seconds after the last offense and keeps pursuing a visible target. The Queen’s screech calls them all to her defense. Once the danger passes, they return to the coins.

## Draugr and hall sentries

**Alpha.118** keeps the standard humanoid animations and bends the Draugr’s long arms at the elbows for archery. The drawing hand follows the bowstring. When loading a crossbow, the free hand pulls the string back and then supports the stock. Both poses work left- and right-handed.

**Alpha.117** uses Minecraft’s humanoid model and renderer for active Draugr, including player and mob possession. Walking, swimming, crouching, riding, attacking and using items follow the standard animation code. Vacant Draugr still slump against walls or lie in their sarcophagi.

**Alpha.70** adds Draugr to newly generated catacombs and mausoleums. Look in open sarcophagi and along the walls. A vacant Draugr stays where it fell. A free player can right-click it to take control and use its inventory. A Lost Soul brings its own temperament. Rippers ignore empty Draugr and their own brood, but can detect a player or Lost Soul inside.

Look for Draugr throughout the crypts, even far from a maggot patrol. Some lie in open sarcophagi in family tombs, sealed rooms and blind alleys. Others slump against the walls at crossings, in side galleries and on shaft balconies. Their placement is independent of the roaming Soul Larvae. Each floor has a larva in each of its four wings, with extra scouts in the processional halls. A larva that spots a physical intruder seeks the nearest visible vacant body within 12 blocks, including other undead and abandoned player bodies. If a player, Lost Soul or another larva gets there first, the larva leaves the occupant alone and looks for another body. Once inside a host, it tries to ring a nearby bell before fighting. Breaking the bell or blocking the route buys time. A larva without a body can still bite exposed spirits.

Most Draugr carry a sword or axe. Maggots can switch between melee weapons, bows and crossbows, spend ammunition, eat golden apples and drink restorative potions. A Potion of Harming heals an undead host. Items spent from an abandoned player's pack stay spent after the player returns.

**Punch a possessed body once as a free spirit** to drive out a maggot or Lost Soul. The same PvP protections apply to another player's body. As of **Alpha.82**, ordinary hits against either inhabitant damage the body through its armor and health. The occupant stays until the body dies or the spirit is removed. When the host dies, its maggot flees or its Lost Soul emerges with the same temperament. Both have a short delay before they can take another host.

Angry and retaliating Neutral Lost Souls can swing the host’s weapon, draw a bow or load a crossbow. They use what the host is holding. Maggots can also search the host’s inventory, switch weapons, heal and raise the alarm. Breaking line of sight interrupts the shot without spending ammunition. Draugr controlled by a maggot or Lost Soul move at up to 2.8 blocks per second on level ground. Player possession keeps the usual walking speed.

The Draugr helmet, chestplate, leggings and boots are four separate pieces with iron armor values. Possess a Draugr to take or replace its gear. Outside the Queen’s Ward, new Draugr in ruins and from spawn eggs have a 60% chance of no armor, a 30% chance of one random piece and a 10% chance of two distinct pieces. Existing bodies keep their equipment. Players and other humanoids wear fitted versions of the Draugr pieces, the Regent’s Mantle and both Collector robes. For a quick test, use a Draugr spawn egg or summon an unequipped body with `/summon soulwastes:draugr`.

## The Queen’s chambers

**Alpha.125** gives the Golden Draugr Skull a broad brow, recessed ruby eyes and a straight jaw inspired by the skeleton skull. Its gold finish catches the light along the brow and cheeks. The block and inventory item share one cuboid.

**Alpha.124** brings back the three original gold pile tops from Alpha.122. Only the borders have changed so adjacent piles meet without a dark line.

**Alpha.123** increases the Ward’s dust density by 2.5× while preserving the size and speed of each grain. Golden Draugr Skulls have their lower jaws back in the same single cuboid. The three coin surfaces share a continuous pattern at the edges. Warded Soul Sandstone now carries a carved amber eye in the same courses as Cut Soul Sandstone.

**Alpha.122** fills the living Queen’s chambers and connecting passages with fine, pale cyan dust in place of biome particles. These motes of ectoplasm drift less than one twentieth of a block per second. The effect ends at the walls. When the Queen dies, normal biome particles return as the remaining motes fade. Torches, attacks and spell effects continue throughout.

Find the Grand Burial Shaft midway along one of the four sides of the sanctum. Look for the four-eyed mural on the wall facing the Queen at the first gallery above the lowest crossing. Defeat the Regent and use its **Regent’s Seal** on any of the nine panels. A circle of soul fire and pale sparks breaks across the mural. The doorway stays open. Opening it consumes one seal in Survival, so finish any business with the guards first.

The Queen’s purple health bar follows her between chambers. At the killing blow the brood scatters, her shell cracks and cyan-white rays shine from her chest. The rays follow her as she reels from side to side, slumps, then rears up with all six claws spread. Her shell dissolves pixel by pixel as the light intensifies. She bursts into souls 5½ seconds after the blow. Her death immediately releases the seals and Warded Soul Sandstone in that Catacomb, including rooms you visit later. You can then break the panels and mine the lining with a pickaxe for ordinary Soul Sandstone. Other Catacombs keep their own protection.

The gate leads into the nearest outer chamber. Four passages meet at the Queen’s central roost. Eight more connect the surrounding chambers in a loop through the fungal gardens, choirs and reliquaries. The tunnels meet the towers at different heights, so look above and below you for an escape route. Catacombs that started generating before Alpha.76 keep their original layout.

When threatened, the Queen favours the opening farther from her attacker. She climbs or dives to line up with the tunnel and keeps flying until she clears the far arch. A blocked passage can drive her through the other exit. She circles the new vault for a few seconds before she can flee again. Loose larvae can follow her through the tunnels and rejoin her after the fight.

In **Alpha.63**, **Phantasmal Eggs** grow in irregular clutches across the floors, walls and ceilings of the vaults. Each patch spreads outward from a random spot until it runs out of space or reaches its target of 8–16 eggs. The larger clutches appear in newly generated catacombs. Existing eggs also vary in size, angle and placement on the stone, keeping the same appearance when you return.

As of **Alpha.64**, a thin film of ectoplasm spreads over the stone beneath each egg. The two crossed strands flex as the shell swells and brightens. Each egg pulses on its own rhythm, once every 1.8 to 2.55 seconds. The film stays fixed against the floor, wall or ceiling.

Brush against a shell, strike it or shoot it and it bursts, releasing one Soul Larva. Rippers can pass through a clutch safely. Removing the supporting block dislodges the egg without hatching it.

In **Alpha.67** the Queen lays new eggs in the vault she occupies. Watch the tip of her abdomen. A small contraction drops a sac while she flies, retreats or draws out a soul. When undisturbed she can also lean back, spread her claws and swing her abdomen forward to throw a sac at a wall or the ceiling. The sac tumbles through the air and spreads its web on landing. As of **Alpha.68**, pale threads trail from the Queen as the sac comes free. A splash of ectoplasm spreads across the surface it strikes and gathers around the shell. It needs empty space against a sturdy face. It passes through creatures harmlessly.

She tries to lay again after about 10–17 seconds. She pauses at 220 eggs in a vault, including the original clutches, and resumes once there is room. Disabling mob griefing prevents new eggs from being laid.

In battle, the Queen can fly up to a reachable egg and tend it for 0.8 seconds. Watch for sparks around the shell. Once she hatches a larva she must wait nine seconds before tending another. Each egg is consumed once, even if you reach it at the same time as the Queen.

The **Ripper Queen** circles between the lower statues and the upper ossuaries with **18 Soul Larvae** clinging to her. Fifteen crawl around her abdomen and three cling to the raised plates of her thorax. She backs away facing her attacker, climbing or dipping to give herself space. In older, low chambers she flies a tighter circuit beneath the hanging fruit. Her alarm summons the catacomb’s Rippers, including wild ones. First spotting an intruder shakes loose **2–4 larvae**. Each damaging hit can dislodge another group. Staying in sight keeps her alert and leaves the remaining larvae clinging to her. The call travels between floors. Responders use loaded passages and share landing spaces. Collectors ignore the call. Her eyes turn red, her hooked mandibles spread and the long upper claws reach forward before she tears out a soul. Back away or break line of sight during her 1.6-second windup to keep your soul.

Defeating the Queen earns **Dethrone the Queen** in the Nether advancement tab. With mob loot enabled, the final explosion 5½ seconds later releases her **Queen’s Crown** and **Queen’s Mantle**, plus **1,500 XP** for a player kill. Both pieces withstand fire and lava. Wear them separately or together on a humanoid, Ripper or Regent. The crown fits the head slot and the mantle fits the chest slot. Both are ceremonial and grant no armor points. Like other cloaks, they stay with the body when you leave it.

The Queen wears a gold crown set with a ruby. Her ragged plum hood wraps around her neck and frames four pale eyes that glow red as she prepares to extract a soul. The mantle covers her raised thorax, with sleeves on the upper pair of arms. A small egg-laying segment moves with the tip of her abdomen. A gold chain hangs from each forearm, with the longest loops on the upper pair. The chains sway as she banks and the torn hem lifts behind her in flight.

The Queen leads turns with her head. Her collar, shoulders and waist flex in sequence, each carrying a pair of claws. The abdomen trails behind in forward flight and settles under her as she slows or retreats. The middle claws pivot at the painted sockets on her thorax. In **Alpha.60**, each Queen has her own pattern of larvae. They inch along their plates and pause at different times. Each larva remembers its spot, so the others stay put when one detaches. Queens from saves older than Alpha.59 hatch 12 additional larvae once. Reloading the area won’t replace casualties.

When the Queen dies, her remaining riders scatter. The surviving brood keeps flying through the ward and hunting exposed souls. Loose larvae, Lost Souls, free spirits and ejected souls pass through creatures without pushing them. Possessed bodies still make physical contact.

A loose larva can bite a free spirit, a separated mob soul or a Lost Soul. To fight a physical intruder it must first occupy a vacant body. The dormant nobles and marksmen give the brood plenty of hosts. An occupied body cannot be taken by another larva, and responding Rippers leave these defenders alone. Driving out a larva restores the host. After the danger passes, survivors can cling to vacant patches on the Queen. While defending her or when her shell is full, some larvae weave around her at different heights and speeds. Most swim in schools across the vault, keeping apart and sometimes inspecting empty bodies. Each larva kicks and glides at its own pace, banking through turns as a ripple travels down its body to the tip of its tail. They break away to hunt exposed souls or claim hosts when the Queen needs help.

For testing, use `/summon soulwastes:ripper_queen` or `/summon soulwastes:soul_larva`. Both have spawn eggs. Use `/give @s soulwastes:phantasmal_egg` to place a clutch of your own. To find the full encounter, run `/locate structure soulwastes:catacombs` in a fresh Nether.

## Collectors

Listen for a Ripper’s voice in a cave and look for pairs of lamps along a carved passage. Each passage leads to one permanent trader. Both lairs generate in new chunks with structures enabled. Use the command for the dimension you are in.

| Trader | Where to look | Command |
| --- | --- | --- |
| The Collector | Overworld caves near a broken Nether portal | `/locate structure soulwastes:collector_lair` |
| Infested Collector | Nether caves near hanging Spoul Fruit | `/locate structure soulwastes:infested_collector_lair` |

Right-click with usable hands to trade. The Overworld Collector is peaceful. Bring emeralds and ordinary supplies to buy Spoul Fruit, Soul Paste, blaze rods, a Ripper Claw, a Soul Scythe, an Amulet of Preservation or a Netherite Upgrade template.

The Infested Collector takes bottled souls. Keep them bottled while you shop. It interrupts trading to hunt a visible free spirit, a Lost Soul or a soul cut loose by a scythe within 24 blocks. Crouching cannot hide a free spirit. Getting inside a body ends the pursuit. It returns to the counter when the hunt ends.

| Payment | Reward |
| --- | --- |
| 1 Neutral Soul | 6 gold ingots |
| 1 Timid Soul | 5 emeralds |
| 2 Teasing Souls | 1 diamond |
| 3 Angry Souls | 1 netherite scrap |
| 3 Kind Souls | 1 enchanted golden apple |

Stock is shared between players and replenishes when you next open the shop at least 24,000 game ticks after the first purchase. Each trader wears a real chest-slot item. A helmet takes the place of the hood on a humanoid. The **Traveller’s Robe** carries satchels and charms. The **Tattered Robe** carries six glass bottles on a Collector or Regent and two on a humanoid. Each holds a miniature animated Lost Soul. These are decorative and do not count as nearby spirits. On a Collector or Regent, pale sparks and tiny soul wisps drift from their corks. The Minimal particle setting hides this effect. Like the Regent’s Mantle, each robe drops if still equipped on death. You can also ring a bell up close, use a charged Soul Scythe during the stun, then possess the empty trader and move its robe. The infestation stays with the body. Both robes can be worn by players, Collectors and Regents.

## Finding the [Soul Wastes](https://imgur.com/a/U8oatjJ)

**Alpha.121** thins the ash in the Soul Wastes. Watch for the occasional ghostly face rising from exposed Soul Sand, Possessed Soul Sand, Soul Soil or Soul Sandstone. These use Minecraft’s `soul` particle.

Explore **new Nether chunks** with the standard Nether generator and **Generate Structures** enabled. Since **Alpha.33**, catacombs, mausoleums and shrines protect their masonry and carved spaces from later terrain decoration, including basalt columns from neighbouring chunks. Single-entrance vaults face the doorway. Existing chunks keep their blocks and partially generated vaults keep their original orientation. For a complete new maze, look for a catacomb entrance at least 144 blocks from previously generated chunks.

**Alpha.75** restores the shared 10-chunk spacing and 6-chunk separation settings for mausoleums and shrines. Catacombs keep their own 14/10 grid and a 3-in-13 chance per candidate before terrain checks. The smaller ruins and infested Collector lairs skip sites that would overlap a reserved catacomb footprint. If two new catacomb footprints would overlap, only one candidate can generate.

Follow the exposed strips of Soul Sandstone for firmer footing through the groves. Thin ledges run along the cliffs above patches of deep sand. Look for three kinds of [sandstone formations](https://imgur.com/a/J6fnH3c). Low boulders spread out in steps, narrow pillars carry overhanging slabs of rock, and arches span the gaps between banks. Small Spoul Shrooms grow on their ledges.

With commands enabled, run these in the Nether. The last column gives example entrance coordinates (X, Y, Z) from a fresh Alpha.14 world on seed `1`. Use the commands to find current locations.

| Destination | Command | Seed 1 |
| --- | --- | --- |
| Soul Wastes | `/locate biome soulwastes:soul_wastes` | All three sites below |
| Shrine | `/locate structure soulwastes:shrine` | `40 77 -424` |
| Mausoleum | `/locate structure soulwastes:mausoleum` | `328 37 -584` |
| Catacombs | `/locate structure soulwastes:catacombs` | `3416 50 968` |

To visit the alpha.10 terrain screenshots on seed `1`, enter the Nether in spectator mode and use these commands. Chunk generation order can change the exact placement of mushrooms and outcrops.

| View | Position and camera angle |
| --- | --- |
| Sandstone arch by the shrine | `/tp @s 34.5 80 -407.5 -103 2` |
| Overhanging capstone | `/tp @s 45.5 80 -399.5 -103 -4` |
| Exposed stone path | `/tp @s 53.5 85 -395.5 20 14` |
| Terraces near the catacombs | `/tp @s -562.5 53 -449.5 24 -4` |

### [Shrines, Mausoleums and Catacombs](https://imgur.com/a/JA4YshC)

- **Shrines** have two overgrown pillars and a scatter of fallen masonry. Look for a stash buried in the sand beside the ruins.
- **Mausoleums** come in five forms. Family tombs have rows of carved sarcophagi. Noble tombs have a carved pediment, grand tombs have side colonnades, ruined tombs have lost part of the roof and sunken tombs begin two blocks below the surrounding ground. Pass the carved Draugr and descend to the offering chest. Look behind the screen for the canopied tomb. Fly down through the two-by-two opening in the west aisle to reach the lower ossuary.
- **Catacombs** have a tall gateway and a broad staircase with switchbacks. The stairs enter the highest of three to five floors. Follow the narrow upper passages to one of thirteen burial shafts. Twelve have a 13-block-wide interior, 20 blocks of open height and a continuous Soul Sandstone staircase spiralling around the walls. The Grand Burial Shaft houses the Regent. Every half-turn reaches a balcony on the opposite side. The broken bridges stop short of the central flight path.

### Sealed crypts

Follow a Kind Soul down a narrow passage on the top floor. Two stone Rippers stand beside a glowing bronze mural. The ward gives no instructions. Warded Soul Sandstone surrounds the chamber until its Queen dies.

Previously started catacombs retain their older stairs and Soul Glass entrances, including parts that generate after the update.

### Fungal growth and cave-ins in Alpha.25

Look for pale roots in cracks in the Soul Sandstone. Follow the debris past the burial niches on the lowest floor. In two processional halls giant Spoul Shrooms have split pillars and grown out over the aisle. The other halls have broken arches and piles of fallen stone. The more overgrown wing varies between catacombs. In the shafts, sand spills down beside the lowest steps and fungi grow under the balconies.

On the upper floor, dig through the cave-in at the end of a narrow excavation. Beyond the chest, a broken stair leads into a pocket of rock filled with Spoul growth. The cavity is enclosed, so you can explore it without cutting through the outer rock. Ruined and sunken mausoleums also have large shrooms growing through the roof and beside the ceremonial tomb.

Watch for hairline cracks in the paving on the entrance floor. Step on **Crumbling Soul Sandstone** and the whole connected patch cracks and sheds dust. Get clear within a second or fall into the room one floor down. Once clear, a second step breaks the patch immediately. A free spirit can float past safely.

Old Fractured Soul Sandstone becomes Soul Sandstone. Loose rubble disappears from the ground, and rubble items become Soul Sandstone. Rooted Soul Sandstone and Spoul Roots still grow in the ruins.

### Exploring the catacombs

The lowest floor has four vaulted processional halls, seven blocks wide and eight high. Burial galleries lead to three to five guarded treasure vaults, family crypts and two Ghoul nests. The spawner and chest lie under the sand between the mushrooms. Upstairs, each floor has its own crossings, side aisles and dead ends. Squeeze through the two-block excavations to find passages that bypass the main halls. Look for cave-ins hiding intact chambers. You can dig through the rubble in these passages.

Watch for skeletal remains in the niches, skulls stacked in ossuary blocks and rows of carved Soul Sandstone sarcophagi. Open tombs sometimes have Possessed Soul Sand beneath them. Spoul Ghouls sleep among the bones until you approach, attack them or disturb their resting place. Idle Lost Souls hover over nearby graves. Timid Souls hide in niches and Kind Souls can lead you to a sealed crypt, waiting outside its ward.

Six Ripper Guards follow separate circuits. Each crosses the bottom floor, flies up a shaft, returns through an elevated passage and dives down the other shaft. Watch for guards coming round blind corners. They sometimes pause to inspect a grave. Wild Rippers can still spawn inside wherever the usual spawn conditions are met.

As of **Alpha.21**, guards meeting head-on bear right to pass in wide halls. In tight arches they can brush past each other without knocking one another off course. A guard that keeps circling near a turn aims for the waypoint directly before resuming its route. These changes also apply to guards in existing saves.

Previously generated rooms retain their original layout and any ladders already placed. New rooms have open flight passages. The default guard nameplate is hidden, including when you aim at a guard. Names you give them with a name tag still appear.

To watch a patrol from the upper gallery, enter the Nether in spectator mode on a fresh Alpha.17 world with seed `1` and run `/tp @s 3374.25 15.12 990.75 -135 36`. A guard enters from the lower north passage, climbs the shaft and heads back along the upper passage. Allow a couple of minutes for a full circuit.

Keep your distance from the patrols and the two guards stationed at each vault. The double Cursed Chest sits on a stepped dais under a cluster of glowing fruit. Both redstone blocks beneath it must lose power to unlock it. You have to stand up to open it the first time. Opening the lid can draw guards, so plan your way out.

### The Regent and the Grand Burial Shaft

One persistent Regent guards the **Grand Burial Shaft**. It stays dead once slain. Existing structure starts keep their old shafts, including chunks that generate after the update. Use `/locate structure soulwastes:catacombs` in a fresh stretch of Nether. You can summon the mob alone with `/summon soulwastes:regent`. It needs the shaft’s open burial places to carry a body away.

The shaft has 25 blocks of open height. Look down past the broken bridges for the ceremonial tomb. The balconies lead to the other floors, with stairs on the east and south walls and Soul Glass panels for shortcuts with Phasing. The other twelve wells let you bypass the fight.

The Regent has 120 health and 10 armour. It circles the graves and listens within 26 blocks. With a clear view it senses a body within 10 blocks or an exposed soul within 17. Phasing shortens these distances. A command cry sends nearby guards to investigate, intercept you or cover the exits. Only existing guards respond. Once engaged, the Regent pursues a visible opponent up to 48 blocks away, even outside the shaft. Duck behind cover and it follows your last visible position for up to four seconds. A distant bell can lure the idle Regent. **Ring a bell within six blocks** to stun it for 2.75 seconds and dismiss its orders. It resists another stun from bells for eight seconds. Two balcony pressure plates connect to bells through repeaters. Rippers can fly across the plates safely.

| Move | What to watch for |
| --- | --- |
| Soul Grasp | The lower hooks scoop in first and the upper pair closes over them. Slip behind the Regent or into cover as the claws swing. A missed grasp can lead straight into a sweep. |
| Royal Sweep | The long upper arms spread wide and scythe inward, followed by the lower hooks. Get behind the Regent or move out of reach. |
| Crossed Guard | Crossed blades absorb most frontal damage. A frontal hit can trigger an immediate flurry. Strike the back. |
| Reaping Flurry | Four cuts, one per arm, starting with the upper pair. Back away and it holds the next cut while pursuing you. Break sight before the next swing to interrupt the sequence. |
| Execution Dive | It rises and commits to a landing spot. Move sideways once it starts down. |

**Funeral Procession.** The Regent can carry off the body it just emptied. On patrol it also looks for visible, vacant bodies nearby, including undead, abandoned player bodies and creatures emptied by a scythe or another Ripper. If the Regent ejects you from a host, it can take that host while your original body stays where you left it. It leaves occupied hosts and bodies already at rest alone.

**Alpha.120** lets a Regent back away from a wall or approach from the side to lift a seated Draugr. If the Regent cannot reach a body or complete a delivery, it leaves that body alone for 30 seconds and can collect another. Other Regents and spirits can still reach the body.

**Alpha.132** disables the captive’s hitbox during transport. Walls and low arches still stop the Regent itself. If the chosen tomb becomes occupied, obstructed, broken or unloaded, the Regent continues toward it. On arrival it lays the body inside if there is room again, or drops it beside the tomb. The normal hitbox returns on release.

**Alpha.133** lets the Regent swat nearby spirits with its free upper claws while the lower arms hold the captive. It keeps flying toward the sarcophagus and can strike to either side or behind it. Dodge out of reach or break line of sight before the claw lands. Regents hunt free players, loose mob spirits and Lost Souls. They spare Soul Maggots.

Any physical hit that deals damage makes the Regent drop the body immediately, even an arrow from a dispenser. The body falls from the claws and can take fall damage. The Regent can fight back immediately. Right-clicking its back does nothing. A bell stun, killing the Regent or the return of a soul extracted by a scythe also frees the body.

**Alpha.131** fixes soulless mobs and slumped Draugr hanging in midair after a drop. Bodies already suspended in a saved world fall when their chunks start ticking again. They keep their equipment and remain available for possession.

Check the two open sarcophagi on the highest balcony first. If neither is available, the Regent can use another nearby open sarcophagus. The body lies face up with its head at the carved head end and keeps its equipment. Right-click your released body to recover your inventory. The usual preservation timer still applies. Possessing a host or breaking the tomb ends its resting pose.

At **48 health or less**, the Regent shrieks, spreads its lower arms and chains attacks. To take its body, stun it in this phase and land a charged Soul Scythe hit. Slay its loose soul with the scythe before it returns, then enter the vacant body as a free spirit. A possessed Regent can fly and use a close-range claw sweep every two seconds.

- Combine a **Regent’s Claw**, Soul Scythe and Soul Paste in any order to make the Regent’s Scythe. Three hits charge it and the next eligible strike tears out a soul.
- Wear the **Regent’s Mantle** in the chest slot to muffle steps, swimming, flapping and landings. Combat and opening chests can still give you away.
- Right-click an ordinary Ripper with the **Regent’s Seal** to pacify it for 12 seconds. The seal takes 30 seconds to recharge.

Weathered Skulls and Skeletal Remains are fragile Draugr relics. Skeletal Remains appear in four scattered arrangements. Mine them with **Silk Touch**. A bare hit, a projectile or a footstep turns them to dust. Ossuaries are ordinary full blocks.

Newly generated closed sarcophagi contain burial offerings. Opening either end reveals the same loot. Expect bones, gold, occasional Soul Paste or a rare piece of Draugr armor. Sarcophagi placed by players start empty.

Sarcophagi are full-width and two blocks long. Place one with a clear block ahead. Use either end of a **closed sarcophagus** to reach the 54 slots beneath its carved effigy. Breaking either end drops the contents and one sarcophagus. **Open sarcophagi** hold bodies, including the Regent’s captives.

**Alpha.126** added six three-block statues of the court before its transformation. All three figures come in stone and gold.

**Alpha.129** carves the clothing, jewellery and armour from the same stone or gold as the figure. The Noble wears a circlet and long stole, the Regent rests both hands on a sword beneath a scalloped mantle, and the Queen wears a high crown. The stone Draugr sentry shares their proportions and plinth, with a ridged helmet, breastplate and long bracers. Existing statues take on these designs automatically.

**Alpha.130** gives the stone court and Draugr the grain and carved edges of Soul Sandstone. The golden court has polished highlights on the faces, hands and regalia, with ruby eyes and inlays like those of the golden Ripper and Regent. Both finishes appear on existing statues, busts and inventory items.

In newly generated mausoleums, look for the stone Regent beside the burial chamber, the Ripper at grand entrances and the Queen in noble tombs. In the Queen’s Ward, golden human figures line the outer galleries. Look up in the central vault to see the human Queen above the clawed Rippers and four-armed Regents. The original stone guardians still stand at sealed crypts and the Regent’s landing. Existing statues keep their forms.

The three-block statues depict the crypt’s defenders. As of **Alpha.79**, the Draugr stands upright as a human sentry in intact armor, before the fungal growth took hold. The Ripper leans forward in a hover and the Regent raises four claws beneath its gilded mantle. Give each statue three blocks of headroom. Leave a block of space around the figure for its claws and cloak. Breaking any section recovers one statue.

Both stone and golden Ripper statues wear the ceremonial cloak in **Alpha.88**. A circlet frames the eyes, and matching bands on the shoulders and wrists flank a long embroidered stole. The golden statue has ruby inlays. The statues in existing worlds also wear the cloak.

In **Alpha.87**, the Queen’s Ward generates Golden Ripper and Golden Regent Statues with inset ruby eyes. The Regent also wears rubies in its regalia. These figures keep their finish when collected and placed elsewhere. Statues outside the ward and those already placed in existing chunks keep their original materials.

Older saves map cracked sarcophagi to open ones and overgrown sarcophagi to closed ones. Legacy one-block stones retain their footprint and have 27 slots when closed. Existing hooded mourners become Draugr busts. Existing two-block statues keep their original carvings. Break and place one again to get the larger figure.

### Tomb traps and Ripper alarms

Ruins generated since Alpha.22 use working redstone. Existing structure starts keep their original layout, including when the rest of the structure generates later. Ordinary crafted chests still follow the normal Cursed Chest rules.

In **Alpha.24**, the hardware takes its appearance from the supporting masonry. Bells on chiseled Soul Sandstone have a weathered metal body. Tripwire hooks backed by that block have iron fittings, and horizontal dispensers on it have a carved face. Cut Soul Sandstone supports the matching pressure plates and marks the hinged grates. This applies to old traps and player builds with the same mounts. All these devices still use their vanilla items, sounds and redstone behaviour.

- **Vault** — One lock rings a bell and the other wakes the dead. Follow each observer's output away from the lock and remove the repeater before mining the redstone block. You can also take the bell or remove its chiseled base. A triggered Grave Seal turns to soul sand and releases up to two Spoul Ghouls where there is space. Watch for one clawing its way up through the broken seal. It stays spent.
- **Mausoleum** — About half are trapped. Their offering chest has a Ghoul or splash poison trap. Removing the skull on the sarcophagus can wake another pair. Watch for pressure plates next to iron floor panels. Fly out through the opening in the west aisle after the plates reset. A plate in the lower chamber can raise a piston gate and wake the dead. Leave the plate to reopen the gate.
- **Catacombs** — Watch the lower corridors for strings between hook posts. Some power two dispensers, others fire darts and sound an alarm. Each dispenser holds three poisoned arrows. Use shears on the string to disarm it. Disturbing a bone block in a burial niche can also trigger a seal. Some side tombs have a trapped lock or a concealed ossuary. Rippers ignore both tripwires and pressure plates.
- **Alarm** — Ringing an ordinary bell draws Rippers within 24 blocks for a short search. Mount it on chiseled Soul Sandstone to call patrolling guards within 80 blocks and wild Rippers and vault sentries within 40. Redstone, projectiles and hand ringing all work. Responders spread out and search for 20–40 seconds after reaching the alarm. At recessed tripwire bells they search the crossing. Guards then retrace their flight to resume patrol or return to their individual vault posts. You can lure guards away from a door this way.

<details>
<summary>Alpha.11 ruin screenshots on seed 1 (includes hidden rooms)</summary>

These camera positions apply to Alpha.11 through Alpha.13. For newer worlds, use the entrance coordinates above.

| View | Position and camera angle |
| --- | --- |
| Overgrown Shrine | `/tp @s 41.5 78 -416.5 172 0` |
| Mausoleum Gate | `/tp @s -633.5 63 -321.5 -15 15` |
| Mausoleum Crypt | `/tp @s -634.5 45 -307.5 -154 -4` |
| Catacomb Stairs | `/tp @s -584.5 52 -431.5 -8 18` |
| Entrance Hall | `/tp @s -581.5 34 -421.5 134 -8` |
| Catacomb Passage | `/tp @s -583.5 34 -435.5 180 -4` |
| Ghoul Nest | `/tp @s -619.5 34 -382.5 102 -6` |
| Guarded Vault | `/tp @s -543.5 34 -456.5 180 -6` |

</details>

### [Buried Remains](https://imgur.com/a/D0k7uGO)

Follow a Kind Soul. Each time you approach, it disappears and reappears closer to the remains. When it stays put, dig directly beneath it. You can catch your guide once it arrives. If you open the chest instead, the soul fills an empty glass bottle in your inventory or rises and fades away, leaving 15 XP if you have no bottle.

Guides search loaded chunks within 48 blocks for unopened Buried Remains. They ignore player storage. Loot includes Soul Paste, Spoul Shrooms and gold, with a chance of finding an Amulet of Preservation.

## Hunting and gathering

The mob models and animations from **Alpha.12** and the Ripper flight changes in **Alpha.13** work in existing chunks, including mobs already in a save. As of **Alpha.14**, Rippers can dive into the ground without taking fall damage. As of **Alpha.16**, ordinary and Possessed Soul Sand no longer slow Rippers down, even when they skim the floor. Both changes apply to existing Rippers and guards.

All three mobs spawn in the Soul Wastes. You can also use their spawn eggs or summon them with `/summon soulwastes:spoul_ghoul`, `/summon soulwastes:lost_soul` and `/summon soulwastes:ripper`.

### [Spoul Ghouls](https://imgur.com/a/4rZYUdR) and [Soul Paste](https://imgur.com/a/7hIxcwv)

Watch for a small tuft of mushrooms sticking out of the Soul Sand. Wild Spoul Ghouls start buried. A Ghoul that spots you within four blocks claws its way out before it can grab you. Striking the exposed mushrooms, digging away the sand or disturbing the bones above a grave also wakes it. Free spirits can slip past.

After four quiet seconds, a Ghoul on stone looks for a short route back to Soul Sand or Possessed Soul Sand. It takes 1.6 seconds to dig in and 0.8 seconds to emerge from full depth. You can interrupt it partway through. Grave sleepers on hard floors lie among the bones.

Spoul Ghouls are undead. Sleeping and awake Ghouls alike start without a soul, so you can possess one without using the Soul Scythe first. A Ripper will hunt a Ghoul only while a player or Lost Soul occupies it.

On stone, a Ghoul plants one long arm at a time and drags itself forward. In soul sand it sinks lower and spreads its arms wide. Ghouls cannot jump. To climb a one-block ledge while possessing one, keep moving into the step. The Ghoul plants its arms, tilts up and pulls its trailing body over the edge. It needs clear space overhead.

When a Ghoul catches you, it hooks both arms around your waist and hangs on as you turn and move. Watch the jaw. It snaps shut with each bite.

Head for Soul Sandstone to slow down a pursuing Ghoul. In soul sand it resists knockback, dives to evade hits and can pull you two blocks under while biting. On hard ground it has to drag you back to sand first. **Tap jump four times** to break its grip. Holding jump counts once. Killing the Ghoul also releases you.

A Ghoul drops Soul Paste and may drop soul sand or a Spoul Shroom. Equip paste in your boots slot to ignore soul sand slowdown and prevent Possessed Soul Sand from taking your XP. The coating wears away in four visual stages over about 256 blocks of walking.

### [Lost Souls](https://imgur.com/a/7kAZMBY) and [Bottled Souls](https://imgur.com/a/VQyQMev)

Each personality has its own expression. Lost Souls have a cool, translucent glow with broad highlights on the sides of their heads. The trailing strands fade where they meet the head so the overlapping layers stay faint. During a scare, the Angry Soul’s head stretches into a taller, screaming face. All five can dive into the ground without taking fall damage.

Use an empty glass bottle on a Lost Soul. Use the filled bottle in the air to release it. Wild souls last about ten minutes of loaded time. Released souls persist across saves. They usually respect walls unless frightened by a Ripper or a player carrying a scythe. Either scythe destroys a Lost Soul in one hit.

**Alpha.94** lets you punch Lost Souls and Soul Larvae (Soul Maggots) while out of your body, including during the amulet’s final flight. Aim at the spirit and use the normal attack button. Each punch follows the usual reach, attack strength and damage cooldown rules.

**Lost Souls and Soul Larvae** are immune to ordinary physical attacks, including punches from a physical body, unenchanted weapons, arrows from ordinary bows and explosions. Both scythes, enchanted weapons, magic potions, Wither damage, dragon breath, lightning, sonic booms and Thorns can hurt them. For arrows, the enchantment on the bow or crossbow at launch counts. A thrown trident uses its own enchantments. Rippers and larvae can still consume Lost Souls. While either spirit is inside a body, physical attacks wound the host. A free spirit can punch the occupant out without hurting the body.

Data packs can add other magical damage types to the `#soulwastes:affects_souls` damage type tag.

| Personality | In the wild | In a reanimated host |
| --- | --- | --- |
| Neutral | Wanders | Strikes back when hit |
| Timid | Whimpers and flees | Runs from nearby creatures |
| Kind | Guides you to Buried Remains | Stays passive |
| Teasing | Circles friends and nearby players, laughing | Follows creatures and makes noise |
| Angry | Vanishes and jumps out in front of you | Attacks nearby creatures |

All Angry Souls share a five-minute scare cooldown per player.

### [The Ripper](https://imgur.com/a/tRBHLfp) and [Ripper Claw](https://imgur.com/a/R87hHR4)

In **Alpha.91**, an alerted Ripper can start its soul rip from **9 blocks** away. The Regent starts its attack sequence within **11 blocks**. As of **Alpha.92**, both hunters keep closing or circling while the hood draws back and the claws spread. Once the hunter launches, it commits to its line. Dodge sideways or put a wall between you and the claws. A hit can draw guards and the Regent up to **48 blocks** after the shooter. They remember their attacker for **10 seconds** and search the last known position if they lose sight.

**Claw counters.** A soulless mob can pass a Ripper safely until it attacks. Even a wild Ripper will fight back with a quick hook (4 damage before armor) and a heavier two-claw strike (7 damage). Guards and Nobles can also open with these cuts against nearby armored or hostile opponents, then attempt a soul rip. The blades only swing in reach. Regents answer soulless attackers with their physical moves.

A hit from a soul-bearing attacker sends a wild Ripper fleeing from its attacker for **five seconds**. A ranged hit sends it away from the shooter. If cornered, it can turn past its attacker to escape down a clear hall. It ignores distractions during the retreat. A close bell can still stun it. Red-eyed Rippers in a rage, catacomb guards and the Regent stand their ground.

When you extract a Ripper or Regent, its body hangs limp with its eyes closed until a soul takes control. The loose spirit glows like a Lost Soul and has no glowing eyes. Both creatures leave their clothing on their physical bodies.

In **Alpha.45**, ring a bell within **six blocks** of a wild Ripper, patrolling guard or vault sentry to interrupt its attack. Measure from the bell itself, even when a tripwire triggers it. Its head and claws droop and pale sparks appear for **2.75 seconds**. The Ripper can investigate the alarm once it recovers. Ringing again within eight seconds of the first stun cannot extend or restart it.

A charged Soul Scythe can extract an ordinary Ripper’s soul at any health during the stun. Outside that window a strike deals ordinary damage and keeps the charge. The Regent still needs to enter its enraged phase first. Strike the loose soul with the scythe before it returns, eat a Spoul Fruit and right-click the vacant body to fly as the Ripper. A Ripper pacified by the Regent’s Seal ignores the alarm but still needs a bell stun for extraction.

In **Alpha.71**, listen for a deeper voice from the Regent and a higher one from the Queen. A Ripper in steady flight waits 8–12 seconds between calls. Hovering breaths are 10–14 seconds apart. Brief stops and takeoffs no longer bring the next call forward. Nearby guards leave one another at least four seconds between ambient calls.

In **Alpha.73**, the Queen's alarm opens with mandible clicks, rises into a rattling cry and echoes through the shafts. It still summons the brood and can sound at most once every 15 seconds.

In **Alpha.43**, wild Rippers and guards share four equally likely hurt sounds. Their death cry, Last Word, finishes at the spot where they died even after they disappear.

In **Alpha.42**, listen for a broken mutter (Fracture) up to 24 blocks away. Patrolling guards sometimes click their mandibles instead. A Ripper that stops to hover wheezes, and nearby sentries take turns calling. Short flutters mark a change in flight, with longer flutters on sustained flights. A sharp recognition call means the Ripper has spotted prey. The strike has its own sound. All cues follow the mob, use the Hostile Creatures volume setting and have subtitles.

Wild Rippers grow Spoul Shrooms and twitch their heads as they hover. They share a weathered purple-brown coat. Vault and patrol guards keep their original appearance. Both use Minecraft’s standard entity renderer.

Look for a single pale mark beneath the torn hood. Ivory patches appear on the face when the Ripper spots prey. In a rage its eyes, central mark and open mouth turn red. The hood leads each turn, climb and dive. The shoulders bank after it, then the bend travels down the back to the torn edge of the mantle. A hovering Ripper hunches forward, lowering its hood and curling its mantle underneath it. Watch for both claws lifting together before a strike.

**Alpha.66** uses Minecraft’s emissive eye layer for the Ripper family. Each body or outfit has one texture for all moods. For resource packs, the 128×128 guard, wild, Regent and Collector skins share `ripper_eyes.png`, `ripper_eyes_alert.png` and `ripper_eyes_rage.png` under `assets/soulwastes/textures/entity/`. The Queen uses `ripper_queen_eyes.png` and `ripper_queen_eyes_rage.png` on her 256×128 layout. Leave unlit areas transparent in the eye masks. The old full-body alert and rage files are no longer used.

In **Alpha.38**, standing up in silence is safe outside a Ripper's sight range. With a clear view it can see your soul within **6 blocks** in a body or **10 blocks** as a free spirit, even when you sneak. Phasing reduces both ranges. An ordinary sighting ends when you break line of sight or move more than 24 blocks away. A hunter you wounded can pursue you farther.

Rippers listen for activity within 16 blocks. Repeated footsteps build up attention, which fades between sounds. Sneaking softens steps. Sprinting, landing, breaking or placing blocks, opening chests, fighting and firing a projectile can draw a Ripper immediately. A Ripper goes to the sound's location and needs a clear view to attack. Try shooting an arrow into a side passage from out of earshot.

Rippers ignore noises from empty bodies and unoccupied undead, including Spoul Ghoul footsteps and skeleton arrows. Once a player or Lost Soul takes control, the host can give itself away by making noise. Alarm bells still call Rippers regardless of who sets them off.

**Alpha.132** gives Rippers, Regents and the Queen a shared soul extraction attack. The victim’s spirit flies out in the shape of the mob. A Lost Soul possessing a host comes out in its own form. Nearby Rippers that see the exposed spirit enter a rage and give chase. If they catch it, the body stays empty. A surviving mob spirit can return, but a spirit torn out by claws waits 2.4 seconds after the Regent puts the body down before flying back.

When a Ripper or Regent consumes a spirit, a burst of ectoplasm marks where it vanished. A thinning trail spills from the hunter’s mouth for 2.4 seconds. Tearing a soul out of a body starts the chase. Only catching and killing it produces the trail.

Loose mob spirits glow like Lost Souls and Soul Maggots. In third person, a free player spirit has a Lost Soul’s floating shape with the player’s own head and visible skin overlay. The face and trailing wisp both glow.

Rippers consume stray Lost Souls and loose mob spirits. They spare other Rippers and the Ender Dragon. The strike separates riders from mounts and leaves the original body alive, silent and available for possession with its equipment intact. Empty bodies and ordinary undead are safe until a soul moves in.

A strike against you sends your spirit flying, leaving the inventory with the body. A Ripper chasing an exposed spirit swings continuously and can damage it on contact. Fly back and use your body to reclaim it. If a Lost Soul or a Soul Larva gets there first, **punch your body once**, then use it. Player invaders follow the PvP rules above.

The Ripper has a 35% chance to drop one claw. For the recipes below, each slash separates rows and a dot marks an empty slot. Use individual nether bricks.

| Output | Pattern | Ingredients |
| --- | --- | --- |
| Soul Scythe | `CP / .B / .B` | C claw, P paste, B nether brick |
| Amulet of Preservation | `P.P / PPP / FCF` | P paste, F Spoul Fruit, C claw |

The temporary alpha.5 recipes have been retired. Harvest fruit from vines and catch souls in bottles.

### [Potions of Phasing](https://imgur.com/a/pbrBj6B)

Brew Soul Paste into an awkward potion for three minutes of Phasing I. Use redstone for eight minutes, or glowstone dust for 90 seconds of Phasing II. Gunpowder and dragon’s breath give splash and lingering versions.

- Walk forward against a wall or hold sneak on a floor. Level I handles thin shapes such as doors, panes and trapdoors. Level II handles one full block. Bedrock, obsidian, crying obsidian, barriers and reinforced deepslate are protected.
- Soul Glass has no collision at either level. Hold against two layers and release to launch back out. Sneaking on a thick floor launches you upward. You are protected from in-wall suffocation, with dense fog inside the block.
- Phasing makes you translucent and harder to detect. Each level costs 20% attack damage and 25% armor. Level I prevents upward swimming. At level II you fall through water.

## Blocks and plants

### [Spoul Shrooms](https://imgur.com/a/DYLlYO5)

Wild giants have fibrous stems five to thirteen blocks tall. Some lean steadily and others double back. Their caps rise on one side and can curl down at the rim. Taller specimens grow smaller shelves along the stem. Cliff colonies fan out from the rock. Look under the outer edges of the caps for bright fruit hanging from thin, forked vines.

The 16×16 cap and stem textures were reconstructed from Endergy’s [Spoul Shroom screenshots](https://imgur.com/a/DYLlYO5). The cap grain lines up across the underside. The top uses the same pattern, since the screenshots show the canopy from below. The stem grain continues across its exposed ends.

Bone meal turns a small shroom into a pair. On soul sand, possessed soul sand or soul soil, use any bottled soul on either form to grow a compact giant. Leave a clear space seven blocks wide and eight blocks tall. The soul is the sacrifice and you keep the bottle. If there isn't enough room the bottle stays full.

Spoul Vines use crossed planes from the branching fronds down to the fruit. The hanging fruit and the lamps share a 6×7×6 bulb and a 4×2×4 collar. The lamp outline follows the fruit as it floats.

- Right-click the glowing tip of a vine to harvest a Spoul Fruit. Wild vines can hang up to three blocks below a cap. Leave the stalk and cap intact for fruit to regrow. Ripe vines emit light level 11. A harvested fruit placed as a lamp still emits level 13.
- Shears collect a vine. Planted vines are decorative, even when attached to a cap.
- Eat [Spoul Fruit](https://imgur.com/a/RvIl7GS) to leave your body, or sneak and use it on a floor or ceiling to place a light. Break the support to make it hover.
- Giant shrooms yield `spoul_stem` and `spoul_cap` for building.

### [Soul Sandstone](https://imgur.com/a/dbEYkEQ)

Alpha.27 uses the reconstructed normal, chiseled, cut and smooth faces. Ordinary Soul Sandstone has a smooth top and a fully cobbled underside. These textures also appear in existing worlds. Disable the optional Alpha.26 sandstone pack to see the built-in artwork.

Soul Sandstone forms deep beds under soul sand, exposed paths, cliff faces and overhangs. Four soul sand in a square craft one Soul Sandstone. Smelt it for smooth stone, craft four in a square for cut stone or stack two regular slabs for the chiseled face. Use a crafting table or stonecutter for slabs, stairs and walls. Cut stone has a slab variant. Smooth stone has slabs and stairs.

### [Soul Glass](https://imgur.com/a/xc8u2Fw)

Smelt soul sand to make Soul Glass. Recover it with Silk Touch.

- A window hides entities whose center is behind Soul Glass from your camera's perspective. You can still see blocks behind it. A piece anywhere above a beacon in its beam column hides the beam and preserves the effects.
- Walk straight into a single layer or hold sneak on top of it to pass through. Leave enough space for your body on the other side.
- Against two layers, keep pressing to build momentum and release to launch backwards. For a vertical launch, stand on a two-layer floor, hold sneak and release. The charge caps after about two seconds. Ordinary solid blocks in the path prevent passage.

### [Possessed Soul Sand](https://imgur.com/a/possessed-soul-sand-tOrXBUc)

Use any bottled soul on ordinary soul sand, or combine them in a crafting grid. The bottle is returned. Listen for whispers in natural patches.

**Alpha.102** recreates the shifting faces from Endergy’s animation on a 16 × 16 grid. Watch the mouths on an empty block for a second to spot the movement. The ten frames play for two ticks each. As the sand takes XP, the eyes brighten from brown to a pulsing amber.

Standing on the block slows you and transfers up to four XP points every five ticks. Each block holds 1,395 points, the cost of levels 0 through 30. Stored XP survives a reload. Mining the block releases the XP as orbs and yields ordinary soul sand, even with Silk Touch. Creative players and free spirits do not deposit XP.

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
- In spirit form a blue glow frames the screen. Cyan hearts on the left show the health shared with your original body. The hotbar, XP bar and first-person hands disappear. Red flashes mean damage reached your body. White flashes mean damage reached your soul. A Soul Scythe can hurt a free spirit.
- The cream ghosts on the right replace hunger and measure preservation. They turn orange at 20% or less. It lasts about two minutes beside your body at 20 TPS and drains faster every 16 blocks. An occupied host restores it. An amulet worn on your original body's head pauses it. At zero, the spirit takes wither damage.
- Experience belongs to each body. Free spirits pass through XP orbs. Possess a fresh mob and you start at level zero. When you leave, the mob keeps its level and progress, including any XP you earned or spent. Return to your own body to recover its XP.
- On death the original body drops its gear and the usual amount of XP at its location. With `keepInventory` enabled you keep both. While possessing a host, your health protects that host. If you die, the host is freed.
- A fatal hit while wearing the amulet in physical form consumes it. XP drops where you were hit unless `keepInventory` is enabled. You have about 20 seconds before withering starts. Fly to safety. The final death leaves a fire-resistant Soul Casing there. Pick it up and use it to unpack your gear. Normal inventory retention rules still apply.
- Travel through portals and save or disconnect while possessing a body. You resume as that host. Your own empty body stays vulnerable in its original dimension while you play. Its display is removed while you are offline. Disconnecting during the amulet's final flight still ends that flight.

## The Soul Scythe

Land four successful melee hits on any combination of targets. Each hit raises the pitch of the cue and fills the red handle. Each scythe keeps its own charge until you spend it. You can put a partially or fully charged scythe away, leave your body or log out between hits. The next strike on an eligible target ejects its spirit. Charge on something tough before trying this on a chicken.

A mob's spirit flies back and evicts an invader. Disconnecting while the spirit is still pursuing you lets it reclaim its body. Strike the loose spirit with the scythe to leave a permanently vacant, motionless body. Killing the original body leaves the spirit to fade. A charged strike against a player controlling a host ejects them, leaving the inventory with that host.

### Borrowing another player's body

An invader uses the body's appearance, full inventory and XP. The owner inherits any gains or spending when they reclaim that body. Each player's account, name, permissions, advancements and Ender Chest remain their own. There is no timer or permanent lock. You can leave voluntarily, die, get ejected by a charged scythe or lose the body to its returning owner. You can travel with the body while the owner controls a different host.

If the displaced owner dies, the invader keeps playing. When the invader eventually leaves a body whose owner has died, its contents drop there. If the owner is alive but offline, the vacated body and its contents wait at that location until they return.

## Hosts and bottled souls

In **Alpha.46**, wild Rippers, Ripper Guards and the Regent can use tools, build, mine and carry an inventory. The Regent holds equipment in its upper pair. The lower pair performs Soul Grasp.

In **Alpha.48**, possessed Rippers and Regents stay in flight even when you touch the floor or double-tap Jump. Hold **Jump** (Space) to climb or **Sneak** (Left Shift) to descend. Release both to hover. The body banks when you turn, stretches out in flight and hunches when you stop.

In **Alpha.88**, wild and guard Rippers wear a **Ripper Cloak** in their chest slot. Removing it exposes the segmented body underneath. Wild Rippers keep their fungal growths. A humanoid can wear the cloak, and a helmet hides the hood. Like the Regent’s Mantle, the cloak stays with the physical body during soul extraction. It has no sound-muffling effect.

The Regent starts with the **Regent’s Mantle** in its chest slot. While possessing it, move the Mantle to your inventory to reveal the body underneath, or equip it again to restore the robes and gold cuffs. The item stays with the body when you leave. Its death rewards include only the Mantle it actually carries.

In **Alpha.47**, items sit in the middle of the curved claws in third person. In first person, equipping an item hides just that claw, so the item stays in clear view. You can still see the Regent’s free lower pair.

Aim at a creature within **3¼ blocks** and press **R** once to rip its soul, even with both hands full. Rebind “Rip Soul” under Miscellaneous. Keep the target in front of you and in sight through the **1.2-second windup**. The attack has a further **0.9 seconds of recovery**.

- On a successful grasp, a living mob’s soul flies free. You recover two hearts and the vacant body keeps its gear. Catch the spirit before it returns to keep the body empty.
- An unoccupied undead mob has no soul to take. A Lost Soul or player inhabiting a host is ejected.
- A player in their own body becomes a free spirit and can reclaim their body and inventory. PvP and team protections apply. Creative players, spectators and free spirits are immune.
- To use the Regent’s sweep, empty both hands and right-click the air. The sweep and grasp share recovery time. Commands, Funeral Procession and the remaining boss attacks stay with the AI.

| Host | Controls and limits |
| --- | --- |
| Chicken | Low gravity, no fall damage, weak attacks |
| Zombie | Normal mining rules, reduced speed and melee reach, vulnerable to daylight |
| Skeleton, pillager, piglin or another equipped mob | Attack, mine and use the host’s gear with the usual controls |
| Villager | Full inventory including items from the villager’s storage |
| Armor stand | Hop to move |
| Wild Ripper or Ripper Guard | Fly, use both claws as hands and press R to rip a soul |
| Regent | All Ripper controls plus an empty-handed sweep with a two-second cooldown |
| Ghast or blaze | Fly and right-click to fire, three-second cooldown |
| Evoker | Right-click the air with both hands empty for a line of fangs, four-second cooldown |
| Other eligible mobs | Basic movement and attacks, flight for selected airborne mobs |
| Another player | Borrow the body's actual inventory. Two players can swap bodies. |

Hosts with hands can use all nine hotbar slots, 27 backpack slots, armor, offhand, crafting and containers. When you leave, the selected stack becomes the mob’s main-hand item. Other stacks stay with the mob and return when you possess it again. Killing a vacant mob drops its extra inventory. Animal armor and saddles stay on the animal.

Hold use to draw a skeleton’s bow. Hold use to load a pillager’s or piglin’s crossbow, then use it again to fire. Real ammunition takes priority. When the host can normally fire that weapon without arrows, you can too. These extra arrows cannot be picked up. Empty both hands for right-click abilities. Rip Soul has its own key and works with items equipped.

Use a bottled soul on a vacant host, or release it into the air. Released souls look for nearby empty hosts, including Draugr and player bodies. Other undead require direct application. A glass bottle catches a released soul.

## Scope and testing

Loose mob souls use a translucent model of the species. Possession uses one scaled player collision box. The client draws the host model on that player. Some species-specific animations and first-person hand models still use player behavior. Try swapping bodies on a private test server before enabling this on a shared world.

With JDK 25 on your path, run the wrapper from the project root. On Windows use `gradlew.bat` in place of `./gradlew`.

```sh
./gradlew build
./gradlew runGameTest
./gradlew runClientGameTest
```

The installable JAR is in `build/libs/`. GameTests are in a separate source set and are excluded from the mod JAR. Server tests cover terrace continuity, arch clearance on slopes, overhangs, branching canopies, cultivated growing space, cliff shelves, fruit regrowth, Ripper landings, guard routes and reloads, alarm response through shafts, trap disarming, pressure plates, tripwires, ruin placement on cliffs, maze connectivity, spiral stair treads and landings, the crypt shell and entry rules, shrine caches, the Ghoul spawner, vault locks and both guide rewards. The client suite needs a working graphics backend and generates a fresh Nether to check terrain, all three ruins, rock cover above and below the shafts, walking routes from the entrance landing, sealed chambers, the buried Ghoul nest, the vault guards, patrols with entity collisions and nameplate visibility. The server also generates all three floor counts and all five mausoleum designs.
