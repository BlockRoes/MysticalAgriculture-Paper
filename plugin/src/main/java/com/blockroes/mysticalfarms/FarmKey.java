package com.blockroes.mysticalfarms;

import java.util.Arrays;
import org.bukkit.block.Block;

/** Ключ позиции фермы: имя мира + координаты блока (блок над грядкой). */
public record FarmKey(String world, int x, int y, int z) {

    public static FarmKey of(Block block) {
        return new FarmKey(block.getWorld().getName(), block.getX(), block.getY(), block.getZ());
    }

    /** Строковый вид {@code world:x:y:z} — хранится в PDC сущностей фермы. */
    public String id() {
        return world + ":" + x + ":" + y + ":" + z;
    }

    /** Обратное к {@link #id()}; null, если строка повреждена. */
    public static FarmKey parse(String s) {
        if (s == null) {
            return null;
        }
        String[] p = s.split(":");
        int n = p.length;
        if (n < 4) {
            return null;
        }
        try {
            int x = Integer.parseInt(p[n - 3]);
            int y = Integer.parseInt(p[n - 2]);
            int z = Integer.parseInt(p[n - 1]);
            String world = String.join(":", Arrays.copyOfRange(p, 0, n - 3));
            return new FarmKey(world, x, y, z);
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
