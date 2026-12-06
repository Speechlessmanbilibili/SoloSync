package io.github.speechlessmanbilibili.solosync.forge;

import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfigSchema;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConstants;
import net.minecraftforge.common.ForgeConfigSpec;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * SoloSync 1.20.1 的 Forge 原生 TOML 配置定义与双向同步桥接器（由 SoloSyncConfigSchema 统一驱动）。
 */
public final class SoloSyncForgeConfig {

    /** 恶魂蓄力膨胀样式枚举 */
    public enum GhastSwellStyle {
        CLASSIC_ENHANCED(SoloSyncConstants.GHAST_STYLE_CLASSIC_ENHANCED),
        PULSING(SoloSyncConstants.GHAST_STYLE_PULSING);

        private final String configValue;

        GhastSwellStyle(String configValue) {
            this.configValue = configValue;
        }

        public String getConfigValue() {
            return configValue;
        }

        public static GhastSwellStyle fromString(String value) {
            return SoloSyncConstants.GHAST_STYLE_PULSING.equals(value) ? PULSING : CLASSIC_ENHANCED;
        }
    }

    public static final ForgeConfigSpec SPEC;
    private static final List<Consumer<SoloSyncConfig>> READERS = new ArrayList<>();
    private static final List<Consumer<SoloSyncConfig>> WRITERS = new ArrayList<>();

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();

        for (SoloSyncConfigSchema.Category cat : SoloSyncConfigSchema.Category.values()) {
            List<SoloSyncConfigSchema.OptionSpec<?>> specs = SoloSyncConfigSchema.optionsFor(SoloSyncConfigSchema.MC_1_20_1, cat);
            if (specs.isEmpty()) {
                continue;
            }
            builder.translation("solosync.configuration." + cat.key).push(cat.key);
            for (SoloSyncConfigSchema.OptionSpec<?> spec : specs) {
                registerSpec(builder, spec);
            }
            builder.pop();
        }

        SPEC = builder.build();
    }

    private static void registerSpec(ForgeConfigSpec.Builder builder, SoloSyncConfigSchema.OptionSpec<?> spec) {
        String langKey = "solosync.configuration." + spec.key;
        if (spec instanceof SoloSyncConfigSchema.BoolOption opt) {
            ForgeConfigSpec.BooleanValue val = builder.translation(langKey).define(opt.key, (boolean) opt.defaultValue);
            READERS.add(cfg -> opt.set(cfg, val.get()));
            WRITERS.add(cfg -> val.set(opt.get(cfg)));
        } else if (spec instanceof SoloSyncConfigSchema.DoubleOption opt) {
            ForgeConfigSpec.DoubleValue val = builder.translation(langKey)
                    .defineInRange(opt.key, (double) opt.defaultValue, opt.min, opt.max);
            READERS.add(cfg -> opt.set(cfg, val.get()));
            WRITERS.add(cfg -> val.set(opt.get(cfg)));
        } else if (spec instanceof SoloSyncConfigSchema.FloatOption opt) {
            ForgeConfigSpec.DoubleValue val = builder.translation(langKey).defineInRange(
                    opt.key,
                    SoloSyncConfigSchema.floatToExactDecimalDouble(opt.defaultValue),
                    SoloSyncConfigSchema.floatToExactDecimalDouble(opt.min),
                    SoloSyncConfigSchema.floatToExactDecimalDouble(opt.max)
            );
            READERS.add(cfg -> opt.set(cfg, val.get().floatValue()));
            WRITERS.add(cfg -> val.set(SoloSyncConfigSchema.floatToExactDecimalDouble(opt.get(cfg))));
        } else if (spec instanceof SoloSyncConfigSchema.LongOption opt) {
            ForgeConfigSpec.LongValue val = builder.translation(langKey)
                    .defineInRange(opt.key, (long) opt.defaultValue, opt.min, opt.max);
            READERS.add(cfg -> opt.set(cfg, val.get()));
            WRITERS.add(cfg -> val.set(opt.get(cfg)));
        } else if (spec instanceof SoloSyncConfigSchema.ChoiceOption opt) {
            if ("ghastSwellStyle".equals(opt.key)) {
                ForgeConfigSpec.EnumValue<GhastSwellStyle> val = builder.translation(langKey)
                        .defineEnum(opt.key, GhastSwellStyle.CLASSIC_ENHANCED);
                READERS.add(cfg -> opt.set(cfg, val.get().getConfigValue()));
                WRITERS.add(cfg -> val.set(GhastSwellStyle.fromString(opt.get(cfg))));
            } else {
                ForgeConfigSpec.ConfigValue<String> val = builder.translation(langKey)
                        .defineInList(opt.key, opt.defaultValue, opt.choices);
                READERS.add(cfg -> opt.set(cfg, val.get()));
                WRITERS.add(cfg -> val.set(opt.get(cfg)));
            }
        }
    }

    private SoloSyncForgeConfig() {
    }

    /**
     * 将 Forge TOML 配置值同步写入核心 SoloSyncConfig。
     */
    public static void syncToCore() {
        SoloSyncConfig cfg = new SoloSyncConfig();
        for (Consumer<SoloSyncConfig> reader : READERS) {
            reader.accept(cfg);
        }
        long rawMid = cfg.entitySyncLodMidBlocks;
        SoloSyncConfig.applyRuntimeValues(cfg);
        if (SoloSyncConfig.get().entitySyncLodMidBlocks != rawMid && SPEC.isLoaded()) {
            writeFromCoreAndSave();
        }
    }

    /**
     * 当游戏内配置界面保存修改时，将核心 SoloSyncConfig 写回 Forge TOML 文件并持久化。
     */
    public static void writeFromCoreAndSave() {
        SoloSyncConfig cfg = SoloSyncConfig.get();
        cfg.sanitize();
        if (!SPEC.isLoaded()) {
            return;
        }
        for (Consumer<SoloSyncConfig> writer : WRITERS) {
            writer.accept(cfg);
        }
        SPEC.save();
    }
}
