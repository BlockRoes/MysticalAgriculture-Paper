package com.blockroes.mysticalfarms;

import java.util.List;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.components.CustomModelDataComponent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

/**
 * Установленная кастомная пашня. Блок под ней остаётся ванильным {@link org.bukkit.Material#FARMLAND}
 * (влажность 7), а внешний вид — {@link ItemDisplay} (куб 1×1×1 высотой как у грядки, 15/16).
 * Отдельный {@link Interaction}-хитбокс не используется: он перехватывал прицел, из‑за чего
 * пропадала рамка выделения блока, а удар ломал пашню мгновенно. Ломание, осмотр и посадка
 * идут по самому блоку FARMLAND. Старые хитбоксы снимаются при ensureEntities.
 * Ключ — координаты самого блока пашни (культура растёт в клетке над ней, ключ фермы — на блок выше).
 */
public final class FarmlandBlock {

    /** Высота грядки в блоке: 15/16. */
    public static final float HEIGHT = 0.9375f;
    /** Центр ItemDisplay по Y от низа блока (половина высоты грядки). */
    private static final double DISPLAY_OFFSET_Y = HEIGHT / 2.0;
    /** Чуть больше блока, чтобы модель не мерцала поверх ванильной грядки. */
    private static final float SCALE_XZ = 1.002f;
    private static final float SCALE_Y = HEIGHT + 0.001f;

    private final FarmKey key;
    private final String typeId;
    private UUID displayUuid;
    private UUID interactionUuid;

    public FarmlandBlock(FarmKey key, String typeId, UUID displayUuid, UUID interactionUuid) {
        this.key = key;
        this.typeId = typeId;
        this.displayUuid = displayUuid;
        this.interactionUuid = interactionUuid;
    }

    public FarmKey key() {
        return key;
    }

    public String typeId() {
        return typeId;
    }

    public UUID displayUuid() {
        return displayUuid;
    }

    public UUID interactionUuid() {
        return interactionUuid;
    }

    /** Мир, если он загружен; иначе null. */
    public World world() {
        return Bukkit.getWorld(key.world());
    }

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

    /** Блок пашни или null, если мир/чанк не загружены. */
    public Block block() {
        return isLoaded() ? world().getBlockAt(key.x(), key.y(), key.z()) : null;
    }

    /** Центр нижней грани блока пашни (x+0.5, y, z+0.5) или null, если мир не загружен. */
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

    /**
     * Находит (по UUID, затем по PDC-тегу) или создаёт ItemDisplay, снимает устаревший Interaction-хитбокс,
     * удаляет дубликаты и приводит модель к текущему типу пашни. Ничего не делает, пока сущности чанка не загружены.
     *
     * @return true, если сохранённые UUID изменились (нужно сохранить farmlands.yml)
     */
    public boolean ensureEntities(FarmlandDefinition def, ModelSettings models, NamespacedKey tag, boolean deepScan) {
        if (!entitiesLoaded()) {
            return false;
        }
        World world = world();
        Location base = center();
        String id = key.id();
        ItemDisplay display = display();
        Interaction hitbox = interaction();

        // Всегда ищем сущности рядом: старый Interaction должен сниматься и на периодической проверке.
        if (deepScan || !deepScan || display == null || hitbox != null || interactionUuid != null) {
            for (Entity e : world.getNearbyEntities(base.clone().add(0, HEIGHT / 2.0, 0), 0.75, 0.75, 0.75)) {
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

        ItemStack visual = visualItem(def, models);
        if (display == null) {
            display = world.spawn(base.clone().add(0, DISPLAY_OFFSET_Y, 0), ItemDisplay.class, d -> {
                d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
                d.setTransformation(new Transformation(new Vector3f(0f, 0f, 0f), new AxisAngle4f(),
                        new Vector3f(SCALE_XZ, SCALE_Y, SCALE_XZ), new AxisAngle4f()));
                d.setPersistent(true);
                d.getPersistentDataContainer().set(tag, PersistentDataType.STRING, id);
                d.setItemStack(visual);
            });
        } else if (!visual.equals(display.getItemStack())) {
            display.setItemStack(visual);
        }
        applyBrightness(display);

        // Хитбокс больше не нужен: он перехватывал ЛКМ и ломал пашню без времени добычи.
        // Снимаем и уже стоящие Interaction, чтобы старые пашни после загрузки чанка тоже чинились.
        if (hitbox != null) {
            hitbox.remove();
            hitbox = null;
        }

        boolean changed = !display.getUniqueId().equals(displayUuid) || interactionUuid != null;
        displayUuid = display.getUniqueId();
        interactionUuid = null;
        return changed;
    }

    /** Освещение модели берём из клетки над пашней (сама клетка пашни освещением не считается). */
    private void applyBrightness(ItemDisplay display) {
        Block block = block();
        if (block == null) {
            return;
        }
        Block up = block.getRelative(BlockFace.UP);
        display.setBrightness(new Display.Brightness(up.getLightFromBlocks(), up.getLightFromSky()));
    }

    /** Удаляет обе сущности пашни (по UUID и, если чанк загружен, по PDC-тегу). */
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
            for (Entity e : world().getNearbyEntities(center().add(0, HEIGHT / 2.0, 0), 0.75, 0.75, 0.75)) {
                if ((e instanceof ItemDisplay || e instanceof Interaction)
                        && id.equals(e.getPersistentDataContainer().get(tag, PersistentDataType.STRING))) {
                    e.remove();
                }
            }
        }
        displayUuid = null;
        interactionUuid = null;
    }

    /** Предмет для ItemDisplay и для предмета пашни: display_material со строковым custom_model_data. */
    public static ItemStack visualItem(FarmlandDefinition def, ModelSettings models) {
        ItemStack stack = new ItemStack(models.displayMaterial());
        ItemMeta meta = stack.getItemMeta();
        CustomModelDataComponent cmd = meta.getCustomModelDataComponent();
        cmd.setStrings(List.of(def.modelKey()));
        Float numeric = models.numeric(def.modelKey());
        cmd.setFloats(numeric == null ? List.of() : List.of(numeric));
        cmd.setColors(def.hasColor() ? List.of(Color.fromRGB(def.colorRgb())) : List.of());
        meta.setCustomModelDataComponent(cmd);
        stack.setItemMeta(meta);
        return stack;
    }
}
