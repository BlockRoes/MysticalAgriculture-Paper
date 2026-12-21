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

        farmlandManager = new FarmlandManager(this, farmlandRegistry, cropRegistry, farmlandItem);
        farmlandManager.load();
        farmlandManager.startTasks();

        farmManager = new FarmManager(this, cropRegistry, seedItem, essenceItem, farmlandManager);
        farmManager.load();
        farmManager.startTasks();
        // через тик: мигрировать старые фермы (WHEAT → воздух) и поднять ItemDisplay/Interaction в загруженных чанках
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

        tierRecipes = new TierRecipes(this, tierItems, ingredientItems);
        int templates = tierRecipes.register();
        getServer().getPluginManager().registerEvents(tierRecipes, this);
        getLogger().info("Рецептов тировых эссенций и кристаллов инфузии: " + TierRecipes.recipeCount()
                + " (шаблонов Bukkit: " + templates + ")");

        seedRecipes = new SeedRecipes(this, cropRegistry, seedItem, essenceItem, tierItems, ingredientItems);
        seedRecipes.load(getConfig());
        getServer().getPluginManager().registerEvents(seedRecipes, this);
        logSeedRecipes();

        MfGui gui = new MfGui(this, cropRegistry, seedItem, essenceItem, farmlandRegistry, farmlandItem, tierItems,
                ingredientItems);
        getServer().getPluginManager().registerEvents(gui, this);

        PluginCommand command = getCommand("mf");
        if (command != null) {
            MfCommand mf = new MfCommand(this, cropRegistry, seedItem, essenceItem,
                    farmlandRegistry, farmlandItem, tierItems, ingredientItems, gui, mobDropListener);
            command.setExecutor(mf);
            command.setTabCompleter(mf);
        } else {
            getLogger().severe("Команда /mf не найдена в plugin.yml!");
        }

        getLogger().info("MysticalFarms включён: культур = " + cropRegistry.all().size()
                + ", типов пашен = " + farmlandRegistry.all().size()
                + ", тировых предметов = " + tierItems.ids().size()
                + ", рецептов тиров = " + TierRecipes.recipeCount()
                + ", ингредиентов = " + ingredientItems.ids().size()
                + ", рецептов семян = " + seedRecipes.seedCount()
                + ", рецептов ингредиентов = " + seedRecipes.ingredientCount()
                + ", рецептов из эссенций = " + seedRecipes.essenceCount()
                + ", посаженных ферм = " + farmManager.size()
                + ", кастомных пашен = " + farmlandManager.size()
                + ", дроп инферия с мобов = " + (mobDropListener.isEnabled() ? "вкл" : "выкл"));
    }

    @Override
    public void onDisable() {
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

    /** Пишет итог по рецептам семян в журнал и полный список рецептов в plugins/MysticalFarms/recipes.txt. */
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

    /** Перечитывает config.yml (команда /mf reload). */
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


