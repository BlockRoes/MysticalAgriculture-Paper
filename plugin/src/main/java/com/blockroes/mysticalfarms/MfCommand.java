package com.blockroes.mysticalfarms;

import java.util.ArrayList;
import java.util.Arrays;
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
 * Команда /mf give, /mf gui, /mf mobdrops и /mf reload.
 *
 * <p>Выдача: {@code /mf give <essence|seed|farmland|item> <ключ> [игрок]}; игрока можно указать и первым
 * ({@code /mf give BlockRoes essence prudentium}), а тип можно опустить для тировых предметов:
 * {@code /mf give prudentium [игрок]}, {@code /mf give infusion_crystal [игрок]}, {@code /mf give master_infusion_crystal [игрок]}.
 */
public final class MfCommand implements CommandExecutor, TabCompleter {

    private static final String PERMISSION = "mysticalfarms.admin";
    private static final String USAGE = "/mf give [игрок] <essence|seed|farmland|item> <ключ> [игрок] | /mf give <prudentium|tercium|imperium|supremium|infusion_crystal|master_infusion_crystal|ингредиент> [игрок] | /mf gui | /mf mobdrops [on|off|toggle|status] | /mf reload";
    private static final Set<String> TYPES = Set.of("essence", "seed", "farmland", "item");

    private final MysticalFarmsPlugin plugin;
    private final CropRegistry registry;
    private final SeedItem seedItem;
    private final EssenceItem essenceItem;
    private final FarmlandRegistry farmlandRegistry;
    private final FarmlandItem farmlandItem;
    private final TierItems tierItems;
    private final IngredientItems ingredients;
    private final MfGui gui;
    private final MobDropListener mobDrops;

    public MfCommand(MysticalFarmsPlugin plugin, CropRegistry registry,
                     SeedItem seedItem, EssenceItem essenceItem,
                     FarmlandRegistry farmlandRegistry, FarmlandItem farmlandItem,
                     TierItems tierItems, IngredientItems ingredients, MfGui gui,
                     MobDropListener mobDrops) {
        this.plugin = plugin;
        this.registry = registry;
        this.seedItem = seedItem;
        this.essenceItem = essenceItem;
        this.farmlandRegistry = farmlandRegistry;
        this.farmlandItem = farmlandItem;
        this.tierItems = tierItems;
        this.ingredients = ingredients;
        this.gui = gui;
        this.mobDrops = mobDrops;
    }

    private static void msg(CommandSender to, String text, NamedTextColor color) {
        to.sendMessage(Component.text(text, color));
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(PERMISSION)) {
            msg(sender, "У вас нет прав на эту команду.", NamedTextColor.RED);
            return true;
        }
        if (args.length == 0) {
            msg(sender, "Использование: " + USAGE, NamedTextColor.YELLOW);
            return true;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        if (sub.equals("reload")) {
            plugin.reloadAll();
            msg(sender, "Конфиг MysticalFarms перезагружен. Культур: " + registry.all().size()
                    + ", типов пашен: " + farmlandRegistry.all().size()
                    + ", тировых предметов: " + tierItems.ids().size(), NamedTextColor.GREEN);
            return true;
        }
        if (sub.equals("gui")) {
            if (!(sender instanceof Player self)) {
                msg(sender, "Команда /mf gui доступна только игрокам.", NamedTextColor.RED);
                return true;
            }
            gui.open(self);
            return true;
        }
        if (sub.equals("mobdrops")) {
            return mobDrops(sender, args);
        }
        if (!sub.equals("give")) {
            msg(sender, "Неизвестная подкоманда. Использование: " + USAGE, NamedTextColor.RED);
            return true;
        }
        return give(sender, new ArrayList<>(Arrays.asList(args).subList(1, args.length)));
    }

    private boolean mobDrops(CommandSender sender, String[] args) {
        if (args.length == 1 || args[1].equalsIgnoreCase("status")) {
            String state = mobDrops.isEnabled() ? "включён" : "выключен";
            int hostilePct = (int) Math.round(mobDrops.hostileChance() * 100.0);
            int passivePct = (int) Math.round(mobDrops.passiveChance() * 100.0);
            String amountRange = mobDrops.minAmount() == mobDrops.maxAmount()
                    ? String.valueOf(mobDrops.minAmount())
                    : mobDrops.minAmount() + "–" + mobDrops.maxAmount();
            msg(sender, "Дроп Инфериевой эссенции с мобов: " + state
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

    private boolean give(CommandSender sender, List<String> t) {
        Player target = null;
        // игрок первым: /mf give BlockRoes essence prudentium
        if (t.size() >= 2 && !TYPES.contains(t.get(0).toLowerCase(Locale.ROOT))) {
            Player first = Bukkit.getPlayerExact(t.get(0));
            if (first != null && tierItems.resolve(t.get(0)) == null && ingredients.resolve(t.get(0)) == null) {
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

        CropDefinition def = null;
        FarmlandDefinition soil = null;
        TierItems.Def tier = null;
        IngredientItems.Def ingredient = null;
        switch (type) {
            case "farmland" -> {
                soil = farmlandRegistry.get(key);
                if (soil == null) {
                    msg(sender, "Неизвестная пашня: «" + key + "». Нажмите Tab для списка.", NamedTextColor.RED);
                    return true;
                }
            }
            case "seed" -> {
                def = registry.resolve(key);
                if (def == null) {
                    msg(sender, "Неизвестный ключ: «" + key + "». Нажмите Tab для списка.", NamedTextColor.RED);
                    return true;
                }
            }
            case "item" -> {
                tier = tierItems.resolve(key);
                if (tier == null) {
                    ingredient = ingredients.resolve(key);
                }
                if (tier == null && ingredient == null) {
                    msg(sender, "Неизвестный предмет: «" + key + "». Доступно: " + String.join(", ", tierItems.ids())
                            + ", " + String.join(", ", ingredients.ids()), NamedTextColor.RED);
                    return true;
                }
            }
            default -> {
                // essence или тип опущен: сперва тировые предметы, затем эссенции культур
                tier = tierItems.resolve(key);
                if (tier == null) {
                    ingredient = ingredients.resolve(key);
                }
                if (tier == null && ingredient == null) {
                    def = registry.resolve(key);
                }
                if (tier == null && ingredient == null && def == null) {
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

        ItemStack stack;
        String name;
        if (soil != null) {
            stack = farmlandItem.create(soil, 1);
            name = soil.displayName();
        } else if (tier != null) {
            stack = tierItems.create(tier, 1);
            name = tier.displayName();
        } else if (ingredient != null) {
            stack = ingredients.create(ingredient, 1);
            name = ingredient.displayName();
        } else if (type.equals("seed")) {
            stack = seedItem.create(def, 1);
            name = def.seedName();
        } else {
            stack = essenceItem.create(def, 1);
            name = def.displayName();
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

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission(PERMISSION)) {
            return List.of();
        }
        List<String> options = new ArrayList<>();
        if (args.length == 1) {
            options.add("give");
            options.add("gui");
            options.add("mobdrops");
            options.add("reload");
        } else if (args[0].equalsIgnoreCase("mobdrops")) {
            if (args.length == 2) {
                options.add("on");
                options.add("off");
                options.add("toggle");
                options.add("status");
            }
        } else if (args[0].equalsIgnoreCase("give")) {
            // базовый индекс типа: 1, либо 2, если первым указан игрок
            int base = 1;
            if (args.length > 2 && !TYPES.contains(args[1].toLowerCase(Locale.ROOT))
                    && Bukkit.getPlayerExact(args[1]) != null && tierItems.resolve(args[1]) == null
                    && ingredients.resolve(args[1]) == null) {
                base = 2;
            }
            int idx = args.length - 1;
            if (idx == base) {
                options.addAll(TYPES);
                options.addAll(tierItems.ids());
                options.addAll(ingredients.ids());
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

