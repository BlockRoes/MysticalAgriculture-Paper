package com.blockroes.mysticalfarms;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashSet;
import java.util.Set;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

/**
 * Главный класс плагина MysticalFarms (Paper 1.21.4).
 */
public final class MysticalFarmsPlugin extends JavaPlugin {

    private CropRegistry cropRegistry;
    private FarmlandRegistry farmlandRegistry;
    private SeedItem seedItem;
    private EssenceItem essenceItem;
    private FarmlandItem farmlandItem;
    private TierItems tierItems;
    private TierRecipes tierRecipes;
    private IngredientItems ingredientItems;
    private SeedRecipes seedRecipes;
    private EssenceFurnaceItems furnaceItems;
    private EssenceFurnaceListener furnaceListener;
    private GearItems gearItems;
    private GearRecipes gearRecipes;
    private GearListener gearListener;
    private AgradditionsItems agradditionsItems;
    private AgradditionsRecipes agradditionsRecipes;
    private FarmlandManager farmlandManager;
    private FarmManager farmManager;
    private MobDropListener mobDropListener;
    private OreItem oreItem;
    private OreManager oreManager;
    private OreGenerator oreGenerator;
    private OreListener oreListener;
    private ResourcePackHost resourcePackHost;
    private UtilityItems utilityItems;
    private UtilityRecipes utilityRecipes;
    private AcceleratorManager accelerators;
    private BukkitTask wateringTask;
    private UtilityListener utilityListener;
    /** Миры, которых ещё не было на диске до загрузки. Только их спавн можно заполнить рудой при первом включении. */
    private final Set<String> freshWorlds = new HashSet<>();

    @Override
    public void onLoad() {
        // Paper не даёт регистрировать события в onLoad, а спавн нового мира
        // создаётся до onEnable. Запоминаем миры, которых ещё нет на диске.
        File container = getServer().getWorldContainer();
        String level = "world";
        File props = new File(container, "server.properties");
        if (props.isFile()) {
            try {
                for (String line : Files.readAllLines(props.toPath(), StandardCharsets.ISO_8859_1)) {
                    if (line.startsWith("level-name=")) {
                        level = line.substring("level-name=".length()).trim();
                    }
                }
            } catch (IOException ignored) {
                // остаётся имя мира по умолчанию
            }
        }
        for (String name : new String[] {level, level + "_nether", level + "_the_end"}) {
            File folder = new File(container, name);
            if (!hasRegionFiles(folder)) {
                freshWorlds.add(name);
            }
        }
    }

    @Override
    public void onEnable() {
        saveDefaultConfig();

        if (cropRegistry == null) {
            cropRegistry = new CropRegistry(getLogger());
            cropRegistry.load(getConfig());
        }
        farmlandRegistry = new FarmlandRegistry(getLogger());
        farmlandRegistry.load(getConfig());

        seedItem = new SeedItem(this);
        essenceItem = new EssenceItem(this);
        farmlandItem = new FarmlandItem(this, cropRegistry);
        tierItems = new TierItems(this, cropRegistry, essenceItem);
        tierItems.load(getConfig());
        ingredientItems = new IngredientItems(this);
        ingredientItems.load(getConfig());
        furnaceItems = new EssenceFurnaceItems(this);
        gearItems = new GearItems(this);
        agradditionsItems = new AgradditionsItems(this);
        agradditionsItems.load(getConfig());

        farmlandManager = new FarmlandManager(this, farmlandRegistry, cropRegistry, farmlandItem);
        farmlandManager.load();
        farmlandManager.startTasks();

        farmManager = new FarmManager(this, cropRegistry, seedItem, essenceItem, farmlandManager);
        farmManager.load();
        farmManager.startTasks();

        oreItem = new OreItem(this, cropRegistry);
        oreManager = new OreManager(this, cropRegistry, oreItem);
        oreManager.load();
        oreManager.startTasks();
        oreGenerator = new OreGenerator(oreManager, getConfig());
        oreListener = new OreListener(this, oreManager, oreItem, oreGenerator);
        getServer().getPluginManager().registerEvents(oreListener, this);

        resourcePackHost = new ResourcePackHost(this);
        startOwnResourcePack();

        getServer().getScheduler().runTask(this, () -> {
            farmlandManager.refreshAll();
            farmManager.refreshAll();
            oreListener.generateFreshWorldChunks(freshWorlds);
            oreManager.refreshAll();
        });

        getServer().getPluginManager().registerEvents(
                new FarmListener(cropRegistry, farmManager, seedItem,
                        farmlandRegistry, farmlandManager, farmlandItem, essenceItem, tierItems), this);

        mobDropListener = new MobDropListener(this, cropRegistry, essenceItem);
        mobDropListener.load(getConfig());
        getServer().getPluginManager().registerEvents(mobDropListener, this);

        furnaceListener = new EssenceFurnaceListener(this, furnaceItems);
        getServer().getPluginManager().registerEvents(furnaceListener, this);
        getServer().getScheduler().runTask(this, furnaceListener::syncLoadedChunks);

        getServer().getPluginManager().registerEvents(new AgradditionsListener(agradditionsItems), this);

        gearListener = new GearListener(this, gearItems);
        gearListener.start();
        getServer().getPluginManager().registerEvents(gearListener, this);

        tierRecipes = new TierRecipes(this, tierItems, ingredientItems);
        int templates = tierRecipes.register();
        getServer().getPluginManager().registerEvents(tierRecipes, this);
        getLogger().info("Рецептов тировых эссенций и кристаллов инфузии: " + TierRecipes.recipeCount()
                + " (шаблонов Bukkit: " + templates + ")");

        gearRecipes = new GearRecipes(this, tierItems, ingredientItems, furnaceItems, gearItems);
        int gearTemplates = gearRecipes.register();
        getServer().getPluginManager().registerEvents(gearRecipes, this);
        getLogger().info("Рецептов печей, инструментов и брони: " + GearRecipes.recipeCount()
                + " (печей: " + furnaceItems.tiers().size()
                + ", инструментов: " + gearItems.toolIds().size()
                + ", брони: " + gearItems.armorIds().size()
                + "; шаблонов Bukkit: " + gearTemplates + ")");

        agradditionsRecipes = new AgradditionsRecipes(this, tierItems, agradditionsItems);
        int agrTemplates = agradditionsRecipes.register();
        getServer().getPluginManager().registerEvents(agradditionsRecipes, this);
        getLogger().info("Рецептов Mystical Agradditions (уголь и яблоки): " + AgradditionsRecipes.recipeCount()
                + " (шаблонов Bukkit: " + agrTemplates + ")");

        utilityItems = new UtilityItems(this);
        accelerators = new AcceleratorManager(this, utilityItems, farmManager);
        accelerators.load();
        accelerators.refreshAll();
        accelerators.start();
        utilityListener = new UtilityListener(utilityItems, farmManager, accelerators);
        getServer().getPluginManager().registerEvents(utilityListener, this);
        wateringTask = getServer().getScheduler().runTaskTimer(this, () -> {
            for (Player player : getServer().getOnlinePlayers()) {
                utilityListener.tickAuto(player);
            }
        }, 5L, 5L);
        utilityRecipes = new UtilityRecipes(this, utilityItems, ingredientItems, gearItems, essenceItem, tierItems);
        utilityRecipes.register();
        getServer().getPluginManager().registerEvents(utilityRecipes, this);

        seedRecipes = new SeedRecipes(this, cropRegistry, seedItem, essenceItem, tierItems, ingredientItems);
        seedRecipes.load(getConfig());
        getServer().getPluginManager().registerEvents(seedRecipes, this);
        logSeedRecipes();

        if (lafun1Present()) {
            MysticalFarmAddon addon = new MysticalFarmAddon(this, cropRegistry, seedItem, essenceItem,
                    farmlandRegistry, farmlandItem, oreItem, utilityItems, tierItems, ingredientItems,
                    furnaceItems, gearItems, agradditionsItems, seedRecipes);
            addon.registerWithCore();
        } else {
            getLogger().info("LAFun1 не установлен: аддон работает сам, без регистрации в ядре.");
        }

        MfGui gui = new MfGui(this, cropRegistry, seedItem, essenceItem, farmlandRegistry, farmlandItem, tierItems,
                ingredientItems, furnaceItems, gearItems, agradditionsItems, utilityItems);
        getServer().getPluginManager().registerEvents(gui, this);

        PluginCommand command = getCommand("mf");
        if (command != null) {
            MfCommand mf = new MfCommand(this, cropRegistry, seedItem, essenceItem,
                    farmlandRegistry, farmlandItem, tierItems, ingredientItems,
                    furnaceItems, gearItems, agradditionsItems, oreItem, utilityItems, gui, mobDropListener);
            command.setExecutor(mf);
            command.setTabCompleter(mf);
        } else {
            getLogger().severe("Команда /mf не найдена в plugin.yml!");
        }

        int totalRecipes = TierRecipes.recipeCount() + GearRecipes.recipeCount() + AgradditionsRecipes.recipeCount()
                + seedRecipes.seedCount() + seedRecipes.ingredientCount() + seedRecipes.essenceCount();
        getLogger().info("MysticalFarms запущен: культур = " + cropRegistry.all().size()
                + ", пашен = " + farmlandRegistry.all().size()
                + ", печей = " + furnaceItems.tiers().size()
                + ", снаряжения = " + gearItems.allIds().size()
                + ", руды = " + oreManager.size()
                + ", всего рецептов = " + totalRecipes
                + ", дроп инферия с мобов = " + (mobDropListener.isEnabled() ? "вкл" : "выкл"));
    }

    @Override
    public void onDisable() {
        if (gearListener != null) {
            gearListener.stop();
        }
        if (agradditionsRecipes != null) {
            agradditionsRecipes.unregister();
        }
        if (gearRecipes != null) {
            gearRecipes.unregister();
        }
        if (tierRecipes != null) {
            tierRecipes.unregister();
        }
        if (seedRecipes != null) {
            seedRecipes.unregister();
        }
        if (farmManager != null) {
            farmManager.stopTasks();
            farmManager.save();
        }
        if (farmlandManager != null) {
            farmlandManager.stopTasks();
            farmlandManager.save();
        }
        if (oreManager != null) {
            oreManager.stopTasks();
            oreManager.save();
        }
        if (resourcePackHost != null) {
            resourcePackHost.stop();
        }
        if (wateringTask != null) {
            wateringTask.cancel();
        }
        if (accelerators != null) {
            accelerators.stop();
            accelerators.save();
        }
        if (utilityRecipes != null) {
            utilityRecipes.unregister();
        }
        getLogger().info("MysticalFarms выключен.");
    }

    private static boolean hasRegionFiles(File folder) {
        if (!folder.isDirectory()) {
            return false;
        }
        File[] candidates = {
                new File(folder, "region"),
                new File(folder, "DIM-1/region"),
                new File(folder, "DIM1/region")
        };
        for (File region : candidates) {
            String[] files = region.list();
            if (!region.isDirectory() || files == null) {
                continue;
            }
            for (String file : files) {
                if (file.endsWith(".mca")) {
                    return true;
                }
            }
        }
        return false;
    }

    private void logSeedRecipes() {
        getLogger().info("Рецептов семян: " + seedRecipes.seedCount() + ", рецептов ингредиентов: "
                + seedRecipes.ingredientCount() + ", рецептов из эссенций: "
                + seedRecipes.essenceCount() + " (шаблонов Bukkit: " + seedRecipes.templateCount() + ")");
        try {
            Files.write(getDataFolder().toPath().resolve("recipes.txt"), seedRecipes.describe(), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            getLogger().warning("Не удалось записать recipes.txt: " + ex.getMessage());
        }
    }

    public void reloadAll() {
        reloadConfig();
        cropRegistry.load(getConfig());
        farmlandRegistry.load(getConfig());
        tierItems.load(getConfig());
        ingredientItems.load(getConfig());
        agradditionsItems.load(getConfig());
        seedRecipes.load(getConfig());
        mobDropListener.load(getConfig());
        logSeedRecipes();
        farmManager.restartTasks();
        oreGenerator.load(getConfig());
        farmlandManager.refreshAll();
        farmManager.refreshAll();
        oreManager.refreshAll();
        startOwnResourcePack();
    }

    /** LAFun1 есть на сервере и уже включён. Проверка через менеджер плагинов, не через жёсткий depend. */
    private boolean lafun1Present() {
        return getServer().getPluginManager().isPluginEnabled("LAFun1");
    }

    /**
     * Свой HTTP на 8163 поднимается только без LAFun1.
     * Если ядро стоит, порт оставляет ему: общий пак с глифами раздаёт LAFun1.
     */
    private void startOwnResourcePack() {
        if (resourcePackHost == null) {
            return;
        }
        if (lafun1Present()) {
            resourcePackHost.stop();
            getLogger().info("Собственная раздача ресурспака выключена: на сервере есть LAFun1, пак с глифами раздаёт ядро.");
            return;
        }
        if (!getConfig().getBoolean("resource_pack.enabled", true)) {
            resourcePackHost.stop();
            getLogger().info("Собственная раздача ресурспака выключена в config.yml (resource_pack.enabled: false).");
            return;
        }
        resourcePackHost.start();
        getServer().getPluginManager().registerEvents(resourcePackHost, this);
    }
}
