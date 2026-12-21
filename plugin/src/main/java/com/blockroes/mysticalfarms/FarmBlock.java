package com.blockroes.mysticalfarms;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.components.CustomModelDataComponent;
import org.bukkit.persistence.PersistentDataType;

/**
 * Посаженная ферма с N стадиями роста (по умолчанию 6: стадии 0..5, 5 = созрело).
 * Блок над грядкой остаётся воздухом; внешний вид — {@link ItemDisplay} с 3D-моделью куста
 * (строковый custom_model_data + цвет культуры на зрелой стадии), клики — {@link Interaction}-хитбокс.
 */
public final class FarmBlock {

    /** ItemDisplay: центр модели 1×1×1 так, чтобы куст стоял вплотную на грядке (высота грядки 15/16). */
    public static final double DISPLAY_OFFSET_Y = 0.4375;
    /** Interaction: низ хитбокса на верхней грани грядки. */
    public static final double INTERACTION_OFFSET_Y = -0.0625;
    public static final float HITBOX_SIZE = 0.8f;

    /** Ванильные культуры, которыми ферма рисовалась в версии без 3D-моделей (миграция → воздух). */
    private static final Set<Material> LEGACY_BLOCKS =
            Set.of(Material.WHEAT, Material.CARROTS, Material.POTATOES, Material.BEETROOTS);

    private final FarmKey key;
    private final String cropId;
    private int stage;
    private UUID displayUuid;
    private UUID interactionUuid;

    public FarmBlock(FarmKey key, String cropId, int stage, UUID displayUuid, UUID interactionUuid) {
        this.key = key;
        this.cropId = cropId;
        this.stage = Math.max(0, stage);
        this.displayUuid = displayUuid;
        this.interactionUuid = interactionUuid;
    }

    public FarmKey key() {
        return key;
    }

    public String cropId() {
        return cropId;
    }

    public int stage() {
        return stage;
    }

    public UUID displayUuid() {
        return displayUuid;
    }

    public UUID interactionUuid() {
        return interactionUuid;
    }

    public boolean isMature(CropDefinition def) {
        return stage >= def.maxStage();
    }

    /** Повышает стадию на {@code by}; возвращает true, если стадия изменилась. */
    public boolean grow(CropDefinition def, int by) {
        int next = Math.min(def.maxStage(), stage + by);
        if (next == stage) {
            return false;
        }
        stage = next;
        return true;
    }

    /** Сбрасывает ферму на стадию 0 после сбора урожая. */
    public void reset() {
        stage = 0;
    }

    /** Мир, если он загружен; иначе null. */
    public World world() {
        return Bukkit.getWorld(key.world());
    }

    /** true, если чанк с фермой загружен (чтобы не подгружать чанки задачей роста). */
    public boolean isLoaded() {
        World world = world();
        return world != null && world.isChunkLoaded(key.x() >> 4, key.z() >> 4);
    }

    /** true, если чанк загружен и его сущности уже подгружены (иначе можно наспавнить дубликаты). */
    public boolean entitiesLoaded() {
        World world = world();
        int cx = key.x() >> 4;
        int cz = key.z() >> 4;
        return world != null && world.isChunkLoaded(cx, cz) && world.getChunkAt(cx, cz).isEntitiesLoaded();
    }

    /** Блок фермы (над грядкой) или null, если мир/чанк не загружены. */
    public Block block() {
        return isLoaded() ? world().getBlockAt(key.x(), key.y(), key.z()) : null;
    }

    /** Центр нижней грани блока фермы (x+0.5, y, z+0.5) или null, если мир не загружен. */
    public Location center() {
        World world = world();
        return world == null ? null : new Location(world, key.x() + 0.5, key.y(), key.z() + 0.5);
    }

    public ItemDisplay display() {
        Entity e = displayUuid == null ? null : Bukkit.getEntity(displayUuid);
        return e instanceof ItemDisplay d && d.isValid() ? d : null;
    }

    public Interaction interaction() {
        Entity e = interactionUuid == null ? null : Bukkit.getEntity(interactionUuid);
        return e instanceof Interaction i && i.isValid() ? i : null;
    }

    /** Убирает старый ванильный блок культуры (WHEAT и т.п.) из клетки фермы. */
    public boolean clearLegacyBlock() {
        Block block = block();
        if (block != null && LEGACY_BLOCKS.contains(block.getType())) {
            block.setType(Material.AIR, false);
            return true;
        }
        return false;
    }

    /**
     * Находит (по UUID, затем по PDC-тегу) или создаёт ItemDisplay + Interaction, удаляет дубликаты
     * и приводит модель к текущей стадии. Ничего не делает, пока сущности чанка не загружены.
     *
     * @return true, если сохранённые UUID изменились (нужно сохранить farms.yml)
     */
    public boolean ensureEntities(CropDefinition def, ModelSettings models, NamespacedKey tag, boolean deepScan) {
        if (!entitiesLoaded()) {
            return false;
        }
        World world = world();
        Location base = center();
        String id = key.id();
        ItemDisplay display = display();
        Interaction hitbox = interaction();

        if (deepScan || display == null || hitbox == null) {
            for (Entity e : world.getNearbyEntities(base.clone().add(0, 0.4, 0), 0.75, 1.0, 0.75)) {
                if (!id.equals(e.getPersistentDataContainer().get(tag, PersistentDataType.STRING))) {
                    continue;
                }
                if (e instanceof ItemDisplay d) {
                    if (display == null) {
                        display = d;
                    } else if (!d.getUniqueId().equals(display.getUniqueId())) {
                        d.remove();
                    }
                } else if (e instanceof Interaction i) {
                    if (hitbox == null) {
                        hitbox = i;
                    } else if (!i.getUniqueId().equals(hitbox.getUniqueId())) {
                        i.remove();
                    }
                }
            }
        }

        ItemStack visual = visualItem(def, stage, models);
        if (display == null) {
            display = world.spawn(base.clone().add(0, DISPLAY_OFFSET_Y, 0), ItemDisplay.class, d -> {
                d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
                d.setPersistent(true);
                d.getPersistentDataContainer().set(tag, PersistentDataType.STRING, id);
                d.setItemStack(visual);
            });
        } else if (!visual.equals(display.getItemStack())) {
            display.setItemStack(visual);
        }

        if (hitbox == null) {
            hitbox = world.spawn(base.clone().add(0, INTERACTION_OFFSET_Y, 0), Interaction.class, i -> {
                i.setInteractionWidth(HITBOX_SIZE);
                i.setInteractionHeight(HITBOX_SIZE);
                i.setResponsive(true);
                i.setPersistent(true);
                i.getPersistentDataContainer().set(tag, PersistentDataType.STRING, id);
            });
        }

        boolean changed = !display.getUniqueId().equals(displayUuid)
                || !hitbox.getUniqueId().equals(interactionUuid);
        displayUuid = display.getUniqueId();
        interactionUuid = hitbox.getUniqueId();
        return changed;
    }

    /** Обновляет модель в ItemDisplay под текущую стадию; false, если ItemDisplay сейчас не найден. */
    public boolean syncVisual(CropDefinition def, ModelSettings models) {
        ItemDisplay display = display();
        if (display == null) {
            return false;
        }
        ItemStack visual = visualItem(def, stage, models);
        if (!visual.equals(display.getItemStack())) {
            display.setItemStack(visual);
        }
        return true;
    }

    /** Удаляет обе сущности фермы (по UUID и, если чанк загружен, по PDC-тегу). */
    public void removeEntities(NamespacedKey tag) {
        ItemDisplay display = display();
        if (display != null) {
            display.remove();
        }
        Interaction hitbox = interaction();
        if (hitbox != null) {
            hitbox.remove();
        }
        if (entitiesLoaded()) {
            String id = key.id();
            for (Entity e : world().getNearbyEntities(center().add(0, 0.4, 0), 0.75, 1.0, 0.75)) {
                if ((e instanceof ItemDisplay || e instanceof Interaction)
                        && id.equals(e.getPersistentDataContainer().get(tag, PersistentDataType.STRING))) {
                    e.remove();
                }
            }
        }
        displayUuid = null;
        interactionUuid = null;
    }

    /** Предмет для ItemDisplay: display_material со строковым custom_model_data стадии (+ цвет на зрелой). */
    public static ItemStack visualItem(CropDefinition def, int stage, ModelSettings models) {
        ItemStack stack = new ItemStack(models.displayMaterial());
        ItemMeta meta = stack.getItemMeta();
        String modelKey = models.modelKey(def, stage);
        CustomModelDataComponent cmd = meta.getCustomModelDataComponent();
        cmd.setStrings(List.of(modelKey));
        Float numeric = models.numeric(modelKey);
        cmd.setFloats(numeric == null ? List.of() : List.of(numeric));
        cmd.setColors(stage >= def.maxStage() ? List.of(Color.fromRGB(def.colorRgb())) : List.of());
        meta.setCustomModelDataComponent(cmd);
        stack.setItemMeta(meta);
        return stack;
    }
}
