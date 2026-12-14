# DBG Training

A standalone addon for **[Dragon Block Galactic](https://www.curseforge.com/minecraft/mc-mods/dragon-block-galactic) 0.3.0-alpha.1 or newer** on Minecraft 1.20.1 (Forge 47.4+): training minigames, a body physique system, mental training against Dragon Block Galactic NPCs, and gym blocks.

All progress goes through Dragon Block Galactic's own **Growth** system, so training raises Base Power the same way charging ki does. The addon only touches the base mod through its public API (growth, stamina, ki, the Build/Muscle sliders); its two small mixins add the exercise poses to the base mod's animations and let carried dumbbells count as weight.

## Features

- **Exercises** (menu: `O` key or `/train`): push-ups, dumbbells, ki conditioning, plank and pull-ups, each with its own minigame and physique stat. Difficulty and rewards scale with gravity and carried weight.
- **Physique**: muscle, fat, endurance, cardio and conditioning (0–1000) that change melee damage, damage taken, speed and knockback, and move the character's body sliders. Fatigue limits overtraining.
- **Mental training**: meditate, enter the Mind Void and fight a Dragon Block Galactic NPC scaled to your Base Power. Win for the biggest growth; lose and you are pulled out before dying.
- **Gym blocks**: connecting pull-up bars (floor or wall), connecting dumbbell racks, connecting training mats and a meditation cushion. Four dumbbell weights (10–250 kg).
- **Multiplayer**: server-authoritative, one Mind Void arena per player, one player per bar segment.

## Download

Ready-to-use jars are in the [`builds`](builds/) folder, newest version at the top of its list.

## Building

1. Install JDK 17.
2. Dragon Block Galactic is not on a public Maven and is not included here. Put your own copy of the mod jar in `libs/` as `libs/dbgalactic-0.3.0.jar` (see `libs/README.txt`).
3. Run `./gradlew build`. The addon jar is written to `build/libs/`.

## License

[MIT](LICENSE) © Hendrilillo. Dragon Block Galactic belongs to its own authors and is not covered by this license.
