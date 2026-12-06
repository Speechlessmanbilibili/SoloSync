package io.github.speechlessmanbilibili.solosync.forge112;

import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfigSchema;
import net.minecraftforge.common.config.ConfigCategory;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.common.config.Property;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * SoloSync 1.12.2 原生 Forge Configuration（solosync.cfg）管理与双向同步桥接器（由 SoloSyncConfigSchema 统一驱动）。
 */
public final class SoloSyncForgeConfig112 {

    private static Configuration config;

    private SoloSyncForgeConfig112() {
    }

    public static void init(File configFile) {
        if (config == null) {
            config = new Configuration(configFile);
        }
        config.load();
        syncFromMemoryAndSave();
    }

    public static Configuration getConfiguration() {
        return config;
    }

    public static List<String> getCategoryNames() {
        List<String> names = new ArrayList<>();
        for (SoloSyncConfigSchema.Category cat : SoloSyncConfigSchema.Category.values()) {
            if (!SoloSyncConfigSchema.optionsFor(SoloSyncConfigSchema.MC_1_12_2, cat).isEmpty()) {
                names.add(cat.key);
            }
        }
        return names;
    }

    /**
     * 将当前内存中的 Forge Configuration 配置项同步写入核心 SoloSyncConfig，并在有变更时持久化到 solosync.cfg。
     * 注意此处不得调用 config.load()，以免将 GuiConfig 刚提交到内存 Property 的新值用磁盘旧值覆盖。
     */
    public static void syncFromMemoryAndSave() {
        if (config == null) {
            return;
        }
        SoloSyncConfig cfg = new SoloSyncConfig();

        for (SoloSyncConfigSchema.Category cat : SoloSyncConfigSchema.Category.values()) {
            List<SoloSyncConfigSchema.OptionSpec<?>> specs = SoloSyncConfigSchema.optionsFor(SoloSyncConfigSchema.MC_1_12_2, cat);
            if (specs.isEmpty()) {
                continue;
            }
            syncCategoryMetadata(cat.key, "solosync.configuration." + cat.key);
            for (SoloSyncConfigSchema.OptionSpec<?> spec : specs) {
                readOption(cat.key, spec, cfg);
            }
        }

        long rawMid = cfg.entitySyncLodMidBlocks;
        cfg.sanitize();
        if (cfg.entitySyncLodMidBlocks != rawMid) {
            Property midProp = config.get(
                    SoloSyncConfigSchema.Category.SYNC.key,
                    "entitySyncLodMidBlocks",
                    (int) cfg.entitySyncLodMidBlocks
            );
            midProp.set((int) cfg.entitySyncLodMidBlocks);
        }
        if (config.hasChanged()) {
            config.save();
        }
        SoloSyncConfig.applyRuntimeValues(cfg);
    }

    private static void readOption(String category, SoloSyncConfigSchema.OptionSpec<?> spec, SoloSyncConfig cfg) {
        if (spec instanceof SoloSyncConfigSchema.BoolOption) {
            SoloSyncConfigSchema.BoolOption opt = (SoloSyncConfigSchema.BoolOption) spec;
            opt.set(cfg, getBool(category, opt.key, opt.defaultValue));
        } else if (spec instanceof SoloSyncConfigSchema.DoubleOption) {
            SoloSyncConfigSchema.DoubleOption opt = (SoloSyncConfigSchema.DoubleOption) spec;
            opt.set(cfg, getDouble(category, opt.key, opt.defaultValue, opt.min, opt.max));
        } else if (spec instanceof SoloSyncConfigSchema.FloatOption) {
            SoloSyncConfigSchema.FloatOption opt = (SoloSyncConfigSchema.FloatOption) spec;
            opt.set(cfg, (float) getDouble(
                    category,
                    opt.key,
                    SoloSyncConfigSchema.floatToExactDecimalDouble(opt.defaultValue),
                    SoloSyncConfigSchema.floatToExactDecimalDouble(opt.min),
                    SoloSyncConfigSchema.floatToExactDecimalDouble(opt.max)
            ));
        } else if (spec instanceof SoloSyncConfigSchema.LongOption) {
            SoloSyncConfigSchema.LongOption opt = (SoloSyncConfigSchema.LongOption) spec;
            opt.set(cfg, (long) getInt(category, opt.key, opt.defaultValue.intValue(), (int) opt.min, (int) opt.max));
        } else if (spec instanceof SoloSyncConfigSchema.ChoiceOption) {
            SoloSyncConfigSchema.ChoiceOption opt = (SoloSyncConfigSchema.ChoiceOption) spec;
            String[] values = opt.choices.toArray(new String[0]);
            opt.set(cfg, getStringChoice(category, opt.key, opt.defaultValue, values));
        }
    }

    private static void syncCategoryMetadata(String categoryName, String langKey) {
        ConfigCategory category = config.getCategory(categoryName);
        category.setLanguageKey(langKey);
    }

    private static boolean getBool(String category, String key, boolean defaultVal) {
        Property prop = config.get(category, key, defaultVal);
        prop.setLanguageKey("solosync.configuration." + key);
        return prop.getBoolean(defaultVal);
    }

    private static int getInt(String category, String key, int defaultVal, int min, int max) {
        Property prop = config.get(category, key, defaultVal);
        prop.setMinValue(min);
        prop.setMaxValue(max);
        prop.setLanguageKey("solosync.configuration." + key);
        return prop.getInt(defaultVal);
    }

    private static double getDouble(String category, String key, double defaultVal, double min, double max) {
        Property prop = config.get(category, key, defaultVal);
        prop.setMinValue(min);
        prop.setMaxValue(max);
        prop.setLanguageKey("solosync.configuration." + key);
        return prop.getDouble(defaultVal);
    }

    private static String getStringChoice(String category, String key, String defaultVal, String[] validValues) {
        Property prop = config.get(category, key, defaultVal, "", validValues);
        prop.setLanguageKey("solosync.configuration." + key);
        return prop.getString();
    }
}
