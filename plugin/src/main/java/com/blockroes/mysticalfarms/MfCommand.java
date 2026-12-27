package com.blockroes.mysticalfarms;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/**
 * Команды плагина:
 * /mf gui, /mf give <seed|essence|farmland|item|furnace|tool|armor> <ключ> [игрок],
 * /mf give <ключ> [игрок], /mf mobdrops [on|off|toggle|status], /mf reload.
 */
public final class MfCommand implements CommandExecutor, TabCompleter {

    private static final String PERMISSION = "mysticalfarms.admin";
    private static final Set<String> TYPES = Set.of("seed", "essence", "farmland", "ore", "item", "furnace", "tool", "armor", "coal", "apple");
    private static final String USAGE = "/mf give <seed|essence|farmland|ore|item|furnace|tool|armor|coal|apple> <ключ> [игрок]";

    private final MysticalFarmsPlugin plugin;
    private final CropRegistry registry;
    private final SeedItem seedItem;
    private final EssenceItem essenceItem;
    private final FarmlandRegistry farmlandRegistry;
    private final FarmlandItem farmlandItem;
    private final TierItems tierItems;
    private final IngredientItems ingredients;
    private final EssenceFurnaceItems furnaces;
    private final GearItems gear;
    private final AgradditionsItems agradditions;
    private final OreItem oreItem;
    private final UtilityItems utilityItems;
    private final MfGui gui;
    private final MobDropListener mobDrops;

    public MfCommand(MysticalFarmsPlugin plugin, CropRegistry registry, SeedItem seedItem, EssenceItem essenceItem,
                     FarmlandRegistry farmlandRegistry, FarmlandItem farmlandItem, TierItems tierItems,
                     IngredientItems ingredients, EssenceFurnaceItems furnaces, GearItems gear,
                     AgradditionsItems agradditions, OreItem oreItem, UtilityItems utilityItems,
                     MfGui gui, MobDropListener mobDrops) {
        this.plugin = plugin;
        this.registry = registry;
        this.seedItem = seedItem;
        this.essenceItem = essenceItem;
        this.farmlandRegistry = farmlandRegistry;
        this.farmlandItem = farmlandItem;
        this.tierItems = tierItems;
        this.ingredients = ingredients;
        this.furnaces = furnaces;
        this.gear = gear;
        this.agradditions = agradditions;
        this.oreItem = oreItem;
        this.utilityItems = utilityItems;
        this.gui = gui;
        this.mobDrops = mobDrops;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(PERMISSION)) {
            msg(sender, "Недостаточно прав (" + PERMISSION + ").", NamedTextColor.RED);
            return true;
        }
        if (args.length == 0) {
            msg(sender, "Использование: /mf gui | " + USAGE + " | /mf mobdrops [on|off|toggle|status] | /mf reload",
                    NamedTextColor.YELLOW);
            return true;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        if (sub.equals("gui")) {
            if (!(sender instanceof Player player)) {
                msg(sender, "Команда /mf gui доступна только игроку.", NamedTextColor.RED);
                return true;
            }
            gui.open(player);
            return true;
        }
        if (sub.equals("reload")) {
            plugin.reloadAll();
            msg(sender, "MysticalFarms: конфиг перезагружен (культур: " + registry.all().size()
                    + ", пашен: " + farmlandRegistry.all().size() + ").", NamedTextColor.GREEN);
            return true;
        }
        if (sub.equals("mobdrops")) {
            return mobdrops(sender, args);
        }
        if (sub.equals("give")) {
            List<String> tokens = new ArrayList<>();
            for (int i = 1; i < args.length; i++) {
                tokens.add(args[i]);
            }
            return give(sender, tokens);
        }
        msg(sender, "Неизвестная подкоманда. Использование: /mf gui | " + USAGE + " | /mf mobdrops | /mf reload",
                NamedTextColor.YELLOW);
        return true;
    }

    private boolean mobdrops(CommandSender sender, String[] args) {
        if (args.length < 2 || args[1].equalsIgnoreCase("status")) {
            String hostilePct = String.format(Locale.US, "%.1f", mobDrops.hostileChance() * 100.0);
            String passivePct = String.format(Locale.US, "%.1f", mobDrops.passiveChance() * 100.0);
            String amountRange = mobDrops.minAmount() == mobDrops.maxAmount()
                    ? String.valueOf(mobDrops.minAmount())
                    : mobDrops.minAmount() + "–" + mobDrops.maxAmount();
            msg(sender, "Дроп Инфериевой эссенции с мобов: " + (mobDrops.isEnabled() ? "ВКЛ" : "ВЫКЛ")
                    + " (враждебные: " + hostilePct + "%, мирные: " + passivePct + "%"
                    + ", боссы: " + mobDrops.bossGuaranteedAmount() + " шт., кол-во: " + amountRange
                    + ", только от игрока: " + (mobDrops.isRequirePlayerKill() ? "да" : "нет") + ").",
                    mobDrops.isEnabled() ? NamedTextColor.GREEN : NamedTextColor.YELLOW);
            return true;
        }
        String action = args[1].toLowerCase(Locale.ROOT);
        switch (action) {
            case "on", "enable", "true" -> {
                mobDrops.setEnabled(true);
                msg(sender, "Дроп Инфериевой эссенции с мобов включён (сохранено в config.yml).", NamedTextColor.GREEN);
            }
            case "off", "disable", "false" -> {
                mobDrops.setEnabled(false);
                msg(sender, "Дроп Инфериевой эссенции с мобов выключен (сохранено в config.yml).", NamedTextColor.YELLOW);
            }
            case "toggle" -> {
                boolean next = !mobDrops.isEnabled();
                mobDrops.setEnabled(next);
                msg(sender, "Дроп Инфериевой эссенции с мобов " + (next ? "включён" : "выключен")
                        + " (сохранено в config.yml).",
                        next ? NamedTextColor.GREEN : NamedTextColor.YELLOW);
            }
            default -> msg(sender, "Использование: /mf mobdrops [on|off|toggle|status]", NamedTextColor.RED);
        }
        return true;
    }

    private boolean isKnownDirectKey(String token) {
        String low = token.toLowerCase(Locale.ROOT);
        return tierItems.resolve(token) != null
                || ingredients.resolve(token) != null
                || furnaces.get(token) != null
                || gear.get(token) != null
                || (low.endsWith("_coal") && agradditions.getCoal(low) != null)
                || (low.endsWith("_apple") && agradditions.getApple(low) != null)
                || OreType.byId(low) != null;
    }

    private boolean give(CommandSender sender, List<String> t) {
        Player target = null;
        if (t.size() >= 2 && !TYPES.contains(t.get(0).toLowerCase(Locale.ROOT))) {
            Player first = Bukkit.getPlayerExact(t.get(0));
            if (first != null && !isKnownDirectKey(t.get(0))) {
                target = first;
                t.remove(0);
            }
        }
        if (t.isEmpty()) {
            msg(sender, "Использование: " + USAGE, NamedTextColor.YELLOW);
            return true;
        }
        String type = t.get(0).toLowerCase(Locale.ROOT);
        String key;
        List<String> rest;
        if (TYPES.contains(type)) {
            if (t.size() < 2) {
                msg(sender, "Использование: " + USAGE, NamedTextColor.YELLOW);
                return true;
            }
            key = t.get(1);
            rest = t.subList(2, t.size());
        } else {
            key = t.get(0);
            type = "";
            rest = t.subList(1, t.size());
        }

        ItemStack stack = null;
        String name = null;

        switch (type) {
            case "farmland" -> {
                FarmlandDefinition soil = farmlandRegistry.get(key);
                if (soil == null) {
                    msg(sender, "Неизвестная пашня: «" + key + "». Нажмите Tab для списка.", NamedTextColor.RED);
                    return true;
                }
                stack = farmlandItem.create(soil, 1);
                name = soil.displayName();
            }
            case "seed" -> {
                CropDefinition def = registry.resolve(key);
                if (def == null) {
                    msg(sender, "Неизвестный ключ: «" + key + "». Нажмите Tab для списка.", NamedTextColor.RED);
                    return true;
                }
                stack = seedItem.create(def, 1);
                name = def.seedName();
            }
            case "ore" -> {
                OreType ore = OreType.byId(key);
                if (ore == null) {
                    msg(sender, "Неизвестный блок: «" + key + "». Нажмите Tab для списка.",
                            NamedTextColor.RED);
                    return true;
                }
                stack = oreItem.create(ore, 1);
                name = ore.displayName();
            }
            case "furnace" -> {
                EssenceFurnaceItems.Def f = furnaces.get(key);
                if (f == null) {
                    msg(sender, "Неизвестная печь: «" + key + "». Доступно: " + String.join(", ", furnaces.tiers()),
                            NamedTextColor.RED);
                    return true;
                }
                stack = furnaces.create(f.tier(), 1);
                name = f.displayName();
            }
            case "tool" -> {
                GearItems.Def g = gear.get(key);
                if (g == null || g.piece().kind != GearItems.Kind.TOOL) {
                    msg(sender, "Неизвестный инструмент: «" + key + "». Нажмите Tab для списка.", NamedTextColor.RED);
                    return true;
                }
                stack = gear.create(g.id());
                name = g.displayName();
            }
            case "armor" -> {
                GearItems.Def g = gear.get(key);
                if (g == null || g.piece().kind != GearItems.Kind.ARMOR) {
                    msg(sender, "Неизвестная броня: «" + key + "». Нажмите Tab для списка.", NamedTextColor.RED);
                    return true;
                }
                stack = gear.create(g.id());
                name = g.displayName();
            }
            case "coal" -> {
                AgradditionsItems.CoalDef c = agradditions.getCoal(key);
                if (c == null) {
                    msg(sender, "Неизвестный уголь: «" + key + "». Доступно: " + String.join(", ", agradditions.coalTiers()),
                            NamedTextColor.RED);
                    return true;
                }
                stack = agradditions.createCoal(c.tier(), 1);
                name = c.displayName();
            }
            case "apple" -> {
                AgradditionsItems.AppleDef a = agradditions.getApple(key);
                if (a == null) {
                    msg(sender, "Неизвестное яблоко: «" + key + "». Доступно: " + String.join(", ", agradditions.appleTiers()),
                            NamedTextColor.RED);
                    return true;
                }
                stack = agradditions.createApple(a.tier(), 1);
                name = a.displayName();
            }
            case "item" -> {
                TierItems.Def tier = tierItems.resolve(key);
                if (tier != null) {
                    stack = tierItems.create(tier, 1);
                    name = tier.displayName();
                } else {
                    IngredientItems.Def ing = ingredients.resolve(key);
                    if (ing != null) {
                        stack = ingredients.create(ing, 1);
                        name = ing.displayName();
                    }
                }
                if (stack == null) {
                    msg(sender, "Неизвестный предмет: «" + key + "». Нажмите Tab для списка.", NamedTextColor.RED);
                    return true;
                }
            }
            default -> {
                TierItems.Def tier = tierItems.resolve(key);
                if (tier != null) {
                    stack = tierItems.create(tier, 1);
                    name = tier.displayName();
                }
                if (stack == null) {
                    IngredientItems.Def ing = ingredients.resolve(key);
                    if (ing != null) {
                        stack = ingredients.create(ing, 1);
                        name = ing.displayName();
                    }
                }
                if (stack == null) {
                    GearItems.Def g = gear.get(key);
                    if (g != null) {
                        stack = gear.create(g.id());
                        name = g.displayName();
                    }
                }
                if (stack == null && utilityItems != null) {
                    UtilityItems.Def util = utilityItems.get(key);
                    if (util != null) {
                        stack = utilityItems.create(util.id());
                        name = util.displayName();
                    }
                }
                if (stack == null) {
                    OreType ore = OreType.byId(key);
                    if (ore != null) {
                        stack = oreItem.create(ore, 1);
                        name = ore.displayName();
                    }
                }
                if (stack == null && key.toLowerCase(Locale.ROOT).endsWith("_furnace")) {
                    EssenceFurnaceItems.Def f = furnaces.get(key);
                    if (f != null) {
                        stack = furnaces.create(f.tier(), 1);
                        name = f.displayName();
                    }
                }
                if (stack == null && key.toLowerCase(Locale.ROOT).endsWith("_coal")) {
                    AgradditionsItems.CoalDef c = agradditions.getCoal(key);
                    if (c != null) {
                        stack = agradditions.createCoal(c.tier(), 1);
                        name = c.displayName();
                    }
                }
                if (stack == null && key.toLowerCase(Locale.ROOT).endsWith("_apple")) {
                    AgradditionsItems.AppleDef a = agradditions.getApple(key);
                    if (a != null) {
                        stack = agradditions.createApple(a.tier(), 1);
                        name = a.displayName();
                    }
                }
                if (stack == null) {
                    CropDefinition def = registry.resolve(key);
                    if (def != null) {
                        stack = essenceItem.create(def, 1);
                        name = def.displayName();
                    }
                }
                if (stack == null) {
                    msg(sender, "Неизвестный ключ: «" + key + "». Нажмите Tab для списка.", NamedTextColor.RED);
                    return true;
                }
            }
        }

        if (target == null) {
            if (!rest.isEmpty()) {
                target = Bukkit.getPlayerExact(rest.get(0));
                if (target == null) {
                    msg(sender, "Игрок «" + rest.get(0) + "» не в сети.", NamedTextColor.RED);
                    return true;
                }
            } else if (sender instanceof Player self) {
                target = self;
            } else {
                msg(sender, "Из консоли укажите игрока: " + USAGE, NamedTextColor.RED);
                return true;
            }
        }

        for (ItemStack left : target.getInventory().addItem(stack).values()) {
            target.getWorld().dropItemNaturally(target.getLocation(), left);
        }
        msg(sender, "Выдано: " + name + " → " + target.getName(), NamedTextColor.GREEN);
        if (target != sender) {
            msg(target, "Вы получили: " + name, NamedTextColor.GREEN);
        }
        return true;
    }

    private List<String> players() {
        List<String> names = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            names.add(p.getName());
        }
        return names;
    }

    private static void msg(CommandSender sender, String text, NamedTextColor color) {
        sender.sendMessage(Component.text(text, color));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission(PERMISSION)) {
            return List.of();
        }
        List<String> options = new ArrayList<>();
        if (args.length == 1) {
            options.addAll(List.of("gui", "give", "mobdrops", "reload"));
        } else if (args.length == 2 && args[0].equalsIgnoreCase("mobdrops")) {
            options.addAll(List.of("on", "off", "toggle", "status"));
        } else if (args[0].equalsIgnoreCase("give")) {
            int base = 1;
            if (args.length > 2 && !TYPES.contains(args[1].toLowerCase(Locale.ROOT))
                    && Bukkit.getPlayerExact(args[1]) != null && !isKnownDirectKey(args[1])) {
                base = 2;
            }
            int idx = args.length - 1;
            if (idx == base) {
                options.addAll(TYPES);
                options.addAll(tierItems.ids());
                options.addAll(ingredients.ids());
                options.addAll(furnaces.ids());
                options.addAll(gear.allIds());
                options.addAll(agradditions.allIds());
                for (OreType ore : OreType.values()) {
                    options.add(ore.id());
                }
                if (utilityItems != null) {
                    options.addAll(utilityItems.ids());
                }
                if (base == 1) {
                    options.addAll(players());
                }
            } else {
                String type = args[base].toLowerCase(Locale.ROOT);
                if (TYPES.contains(type)) {
                    if (idx == base + 1) {
                        switch (type) {
                            case "essence" -> {
                                options.addAll(tierItems.ids());
                                options.addAll(registry.essenceKeys());
                            }
                            case "item" -> {
                                options.addAll(tierItems.ids());
                                options.addAll(ingredients.ids());
                            }
                            case "seed" -> options.addAll(registry.seedKeys());
                            case "ore" -> {
                                for (OreType ore : OreType.values()) {
                                    options.add(ore.id());
                                }
                            }
                            case "furnace" -> options.addAll(furnaces.tiers());
                            case "tool" -> options.addAll(gear.toolIds());
                            case "armor" -> options.addAll(gear.armorIds());
                            case "coal" -> options.addAll(agradditions.coalTiers());
                            case "apple" -> options.addAll(agradditions.appleTiers());
                            default -> options.addAll(farmlandRegistry.ids());
                        }
                    } else if (idx == base + 2 && base == 1) {
                        options.addAll(players());
                    }
                } else if (idx == base + 1 && base == 1) {
                    options.addAll(players());
                }
            }
        }
        String prefix = args[args.length - 1].toLowerCase(Locale.ROOT);
        options.removeIf(o -> !o.toLowerCase(Locale.ROOT).startsWith(prefix));
        return options;
    }
}
