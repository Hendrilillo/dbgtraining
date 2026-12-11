package com.hendrilillo.dbgtraining.physique;

import com.blockyfy.dbgalactic.capability.KiPlayer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;

import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;

/**
 * This addon's per-player save data: physique values and training fatigue.
 *
 * Stored inside the player's own save under PlayerPersisted, so it belongs to that
 * world/server only, survives death and End exits, and needs no extra file. It is
 * also tied to the base mod's character life id: when a Dragon Block Galactic
 * character is reset or reborn (new life id), the physique starts over with it.
 */
public final class PhysiqueData {

    private static final String ROOT = "dbgtraining";
    public static final double STARTING_FAT = 150.0;

    private final Map<PhysiqueStat, Double> values = new EnumMap<>(PhysiqueStat.class);
    private double fatigue;
    private String lifeId = "";
    /** The player's own slider choice; -1 = not captured yet. */
    private float baseBuild = -1f;
    private float baseMuscle = -1f;
    /** What this addon last wrote into the sliders, to notice the player's own edits. */
    private float lastBuild = -1f;
    private float lastMuscle = -1f;

    private PhysiqueData() {
        for (PhysiqueStat s : PhysiqueStat.values()) {
            values.put(s, s == PhysiqueStat.FAT ? STARTING_FAT : 0.0);
        }
    }

    public static PhysiqueData get(Player player) {
        CompoundTag persisted = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        PhysiqueData data = new PhysiqueData();
        if (persisted.contains(ROOT, 10)) {
            data.load(persisted.getCompound(ROOT));
        }
        UUID life = KiPlayer.get(player).resolve().map(KiPlayer::getCharacterLifeId).orElse(null);
        String current = life == null ? "" : life.toString();
        if (!current.isEmpty() && !current.equals(data.lifeId)) {
            if (!data.lifeId.isEmpty()) {
                PhysiqueData fresh = new PhysiqueData();
                fresh.lifeId = current;
                return fresh;
            }
            data.lifeId = current;
        }
        return data;
    }

    public void save(Player player) {
        CompoundTag persisted = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        persisted.put(ROOT, write());
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, persisted);
    }

    private void load(CompoundTag tag) {
        for (PhysiqueStat s : PhysiqueStat.values()) {
            String key = s.name().toLowerCase(java.util.Locale.ROOT);
            if (tag.contains(key, 99)) {
                values.put(s, clamp(tag.getDouble(key)));
            }
        }
        fatigue = Math.max(0, Math.min(100, tag.getDouble("fatigue")));
        lifeId = tag.getString("lifeId");
        baseBuild = tag.contains("baseBuild") ? tag.getFloat("baseBuild") : -1f;
        baseMuscle = tag.contains("baseMuscle") ? tag.getFloat("baseMuscle") : -1f;
        lastBuild = tag.contains("lastBuild") ? tag.getFloat("lastBuild") : -1f;
        lastMuscle = tag.contains("lastMuscle") ? tag.getFloat("lastMuscle") : -1f;
    }

    private CompoundTag write() {
        CompoundTag tag = new CompoundTag();
        for (PhysiqueStat s : PhysiqueStat.values()) {
            tag.putDouble(s.name().toLowerCase(java.util.Locale.ROOT), values.get(s));
        }
        tag.putDouble("fatigue", fatigue);
        tag.putString("lifeId", lifeId);
        tag.putFloat("baseBuild", baseBuild);
        tag.putFloat("baseMuscle", baseMuscle);
        tag.putFloat("lastBuild", lastBuild);
        tag.putFloat("lastMuscle", lastMuscle);
        return tag;
    }

    private static double clamp(double v) {
        return Double.isFinite(v) ? Math.max(0, Math.min(PhysiqueStat.MAX, v)) : 0;
    }

    public double get(PhysiqueStat s) {
        return values.get(s);
    }

    public void set(PhysiqueStat s, double v) {
        values.put(s, clamp(v));
    }

    public void add(PhysiqueStat s, double delta) {
        set(s, get(s) + delta);
    }

    public double fatigue() {
        return fatigue;
    }

    public void setFatigue(double f) {
        fatigue = Double.isFinite(f) ? Math.max(0, Math.min(100, f)) : 0;
    }

    public BodyState bodyState() {
        return BodyState.of(get(PhysiqueStat.MUSCLE), get(PhysiqueStat.FAT));
    }

    public float baseBuild() { return baseBuild; }
    public float baseMuscle() { return baseMuscle; }
    public float lastBuild() { return lastBuild; }
    public float lastMuscle() { return lastMuscle; }

    public void setSliders(float baseBuild, float baseMuscle, float lastBuild, float lastMuscle) {
        this.baseBuild = baseBuild;
        this.baseMuscle = baseMuscle;
        this.lastBuild = lastBuild;
        this.lastMuscle = lastMuscle;
    }
}
