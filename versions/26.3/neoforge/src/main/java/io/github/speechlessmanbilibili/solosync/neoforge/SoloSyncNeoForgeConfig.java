package io.github.speechlessmanbilibili.solosync.neoforge;

import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfigSchema;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConstants;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.TranslatableEnum;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * SoloSync 26.3 的 NeoForge 原生 TOML 配置定义与同步桥接器（由 SoloSyncConfigSchema 统一驱动）。
 * 直接对接 NeoForge 内置 ConfigurationScreen，改动在加载与重载事件触发时实时生效。
 */
public final class SoloSyncNeoForgeConfig {

    /** 恶魂蓄力膨胀样式枚举，供 NeoForge 原生配置界面自动生成带本地化名称的循环按钮 */
    public enum GhastSwellStyle implements TranslatableEnum {
        CLASSIC_ENHANCED(SoloSyncConstants.GHAST_STYLE_CLASSIC_ENHANCED),
        PULSING(SoloSyncConstants.GHAST_STYLE_PULSING);

        private final String configValue;

        GhastSwellStyle(String configValue) {
            this.configValue = configValue;
        }

        public String getConfigValue() {
            return configValue;
        }

        @Override
        public Component getTranslatedName() {
            return Component.translatable("solosync.configuration.ghastSwellStyle." + configValue);
        }
    }

    public static final ModConfigSpec SPEC;
    private static final List<Consumer<SoloSyncConfig>> READERS = new ArrayList<>();
    private static ModConfigSpec.LongValue entitySyncLodMidValue;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();

        for (SoloSyncConfigSchema.Category cat : SoloSyncConfigSchema.Category.values()) {
            List<SoloSyncConfigSchema.OptionSpec<?>> specs = SoloSyncConfigSchema.optionsFor(SoloSyncConfigSchema.MC_26_3, cat);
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

    private static void registerSpec(ModConfigSpec.Builder builder, SoloSyncConfigSchema.OptionSpec<?> spec) {
        String langKey = "solosync.configuration." + spec.key;
        if (spec instanceof SoloSyncConfigSchema.BoolOption opt) {
            ModConfigSpec.BooleanValue val = builder.translation(langKey).define(opt.key, (boolean) opt.defaultValue);
            READERS.add(cfg -> opt.set(cfg, val.get()));
        } else if (spec instanceof SoloSyncConfigSchema.DoubleOption opt) {
            ModConfigSpec.DoubleValue val = builder.translation(langKey)
                    .defineInRange(opt.key, (double) opt.defaultValue, opt.min, opt.max);
            READERS.add(cfg -> opt.set(cfg, val.get()));
        } else if (spec instanceof SoloSyncConfigSchema.FloatOption opt) {
            ModConfigSpec.DoubleValue val = builder.translation(langKey).defineInRange(
                    opt.key,
                    SoloSyncConfigSchema.floatToExactDecimalDouble(opt.defaultValue),
                    SoloSyncConfigSchema.floatToExactDecimalDouble(opt.min),
                    SoloSyncConfigSchema.floatToExactDecimalDouble(opt.max)
            );
            READERS.add(cfg -> opt.set(cfg, val.get().floatValue()));
        } else if (spec instanceof SoloSyncConfigSchema.LongOption opt) {
            ModConfigSpec.LongValue val = builder.translation(langKey)
                    .defineInRange(opt.key, (long) opt.defaultValue, opt.min, opt.max);
            READERS.add(cfg -> opt.set(cfg, val.get()));
            if ("entitySyncLodMidBlocks".equals(opt.key)) {
                entitySyncLodMidValue = val;
            }
        } else if (spec instanceof SoloSyncConfigSchema.ChoiceOption opt) {
            if ("ghastSwellStyle".equals(opt.key)) {
                ModConfigSpec.EnumValue<GhastSwellStyle> val = builder.translation(langKey)
                        .defineEnum(opt.key, GhastSwellStyle.CLASSIC_ENHANCED);
                READERS.add(cfg -> opt.set(cfg, val.get().getConfigValue()));
            } else {
                ModConfigSpec.ConfigValue<String> val = builder.translation(langKey)
                        .defineInList(opt.key, opt.defaultValue, opt.choices);
                READERS.add(cfg -> opt.set(cfg, val.get()));
            }
        }
    }

    private SoloSyncNeoForgeConfig() {
    }

    /**
     * 将 NeoForge TOML 配置值同步写入核心 SoloSyncConfig 实例。
     */
    public static void syncToCore() {
        SoloSyncConfig cfg = new SoloSyncConfig();
        for (Consumer<SoloSyncConfig> reader : READERS) {
            reader.accept(cfg);
        }
        long rawMid = cfg.entitySyncLodMidBlocks;
        SoloSyncConfig.applyRuntimeValues(cfg);
        long sanitizedMid = SoloSyncConfig.get().entitySyncLodMidBlocks;
        if (sanitizedMid != rawMid && entitySyncLodMidValue != null && SPEC.isLoaded()) {
            entitySyncLodMidValue.set(sanitizedMid);
            SPEC.save();
        }
    }
}
