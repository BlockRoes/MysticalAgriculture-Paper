package com.blockroes.mysticalfarms;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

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
    private GearItems gearItems;
    private GearRecipes gearRecipes;
    private GearListener gearListener;
    private FarmlandManager farmlandManager;
    private FarmManager farmManager;
    private MobDropListener mobDropListener;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        cropRegistry = new CropRegistry(getLogger());
        cropRegistry.load(getConfig());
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

        farmlandManager = new FarmlandManager(this, farmlandRegistry, cropRegistry, farmlandItem);
        farmlandManager.load();
        farmlandManager.startTasks();

        farmManager = new FarmManager(this, cropRegistry, seedItem, essenceItem, farmlandManager);
        farmManager.load();
        farmManager.startTasks();
        getServer().getScheduler().runTask(this, () -> {
            farmlandManager.refreshAll();
            farmManager.refreshAll();
        });

        getServer().getPluginManager().registerEvents(
                new FarmListener(cropRegistry, farmManager, seedItem,
                        farmlandRegistry, farmlandManager, farmlandItem, essenceItem, tierItems), this);

        mobDropListener = new MobDropListener(this, cropRegistry, essenceItem);
        mobDropListener.load(getConfig());
        getServer().getPluginManager().registerEvents(mobDropListener, this);

        getServer().getPluginManager().registerEvents(new EssenceFurnaceListener(furnaceItems), this);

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

        seedRecipes = new SeedRecipes(this, cropRegistry, seedItem, essenceItem, tierItems, ingredientItems);
        seedRecipes.load(getConfig());
        getServer().getPluginManager().registerEvents(seedRecipes, this);
        logSeedRecipes();

        MfGui gui = new MfGui(this, cropRegistry, seedItem, essenceItem, farmlandRegistry, farmlandItem, tierItems,
                ingredientItems, furnaceItems, gearItems);
        getServer().getPluginManager().registerEvents(gui, this);

        PluginCommand command = getCommand("mf");
        if (command != null) {
            MfCommand mf = new MfCommand(this, cropRegistry, seedItem, essenceItem,
                    farmlandRegistry, farmlandItem, tierItems, ingredientItems,
                    furnaceItems, gearItems, gui, mobDropListener);
            command.setExecutor(mf);
            command.setTabCompleter(mf);
        } else {
            getLogger().severe("Команда /mf не найдена в plugin.yml!");
        }

        int totalRecipes = TierRecipes.recipeCount() + GearRecipes.recipeCount()
                + seedRecipes.seedCount() + seedRecipes.ingredientCount() + seedRecipes.essenceCount();
        getLogger().info("MysticalFarms запущен: культур = " + cropRegistry.all().size()
                + ", пашен = " + farmlandRegistry.all().size()
                + ", печей = " + furnaceItems.tiers().size()
                + ", снаряжения = " + gearItems.allIds().size()
                + ", всего рецептов = " + totalRecipes
                + ", дроп инферия с мобов = " + (mobDropListener.isEnabled() ? "вкл" : "выкл"));
    }

    @Override
    public void onDisable() {
        if (gearListener != null) {
            gearListener.stop();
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
        getLogger().info("MysticalFarms выключен.");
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
        seedRecipes.load(getConfig());
        mobDropListener.load(getConfig());
        logSeedRecipes();
        farmManager.restartTasks();
        farmlandManager.refreshAll();
        farmManager.refreshAll();
    }
}
