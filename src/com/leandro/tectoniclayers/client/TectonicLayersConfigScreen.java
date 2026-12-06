package com.leandro.tectoniclayers.client;

import com.leandro.tectoniclayers.TectonicLayersConfig;
import com.leandro.tectoniclayers.TectonicLayersMod;
import com.leandro.tectoniclayers.stack.StackConfigStore;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationContext;
import net.minecraft.core.Registry;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;

/**
 * Tectonic Layers stack configuration screen.
 *
 * Same layout and behaviour as the original 2.0.1 screen by Pepitaaf; the hardcoded (Spanish) text
 * was replaced with translation keys so the screen follows the game's selected language
 * (assets/tectoniclayers/lang/*.json, falling back to en_us).
 */
public final class TectonicLayersConfigScreen extends Screen {
    private static final int HEIGHT_STEP = 16;
    private final Screen parent;
    private final CreateWorldScreen createWorldScreen;
    private final List<ResourceKey<LevelStem>> stackTopToBottom;
    private final Map<String, StackConnectionMode> boundaryModes;
    private ResourceKey<LevelStem> spawnStem;
    private Integer overworldMinYOverride;
    private Integer overworldMaxYOverride;
    private Button spawnButton;
    private Button addButton;
    private final List<RowPreview> rowPreviews = new ArrayList<>();

    TectonicLayersConfigScreen(Screen parent) {
        this(parent, parent instanceof CreateWorldScreen createWorldScreen ? createWorldScreen : null);
    }

    TectonicLayersConfigScreen(Screen parent, CreateWorldScreen createWorldScreen) {
        super(Component.translatable("tectoniclayers.config.title"));
        this.parent = parent;
        this.createWorldScreen = createWorldScreen;
        StackConfigStore.StackConfigData data = StackConfigStore.load();
        this.stackTopToBottom = new ArrayList<>();

        for (String id : data.stackTopToBottom()) {
            this.stackTopToBottom.add(StackConfigStore.toStem(id));
        }

        this.boundaryModes = new LinkedHashMap<>();

        for (Entry<String, String> entry : data.boundaryModes().entrySet()) {
            try {
                this.boundaryModes.put(entry.getKey(), StackConnectionMode.valueOf(entry.getValue()));
            } catch (IllegalArgumentException ignored) {
            }
        }

        this.spawnStem = StackConfigStore.toStem(data.spawnDimensionId());
        if (!this.stackTopToBottom.contains(this.spawnStem)) {
            this.spawnStem = this.stackTopToBottom.contains(LevelStem.OVERWORLD) ? LevelStem.OVERWORLD : this.stackTopToBottom.get(0);
        }

        this.overworldMinYOverride = data.overworldMinYOverride();
        this.overworldMaxYOverride = data.overworldMaxYOverride();
    }

    @Override
    protected void init() {
        this.rebuildWidgets();
    }

    @Override
    protected void rebuildWidgets() {
        this.clearWidgets();
        this.rowPreviews.clear();
        int left = this.panelLeft();
        int width = this.panelWidth();
        int y = 52;
        this.addRenderableOnly(new StringWidget(left, y, width, 12, Component.translatable("tectoniclayers.config.order_hint"), this.font).alignLeft());
        y += 14;
        this.addRenderableOnly(new StringWidget(left, y, width, 12, Component.translatable("tectoniclayers.config.anchor_hint"), this.font).alignLeft());
        y += 26;
        this.addRenderableOnly(new StringWidget(left, y, width, 12, Component.translatable("tectoniclayers.config.spawn_and_height"), this.font).alignLeft());
        y += 16;
        this.spawnButton = this.addRenderableWidget(
            Button.builder(
                    Component.translatable("tectoniclayers.config.spawn", displayName(this.spawnStem)),
                    button -> Minecraft.getInstance()
                        .setScreen(
                            new StemPickerScreen(
                                this, Component.translatable("tectoniclayers.config.pick_spawn"), new ArrayList<>(this.stackTopToBottom), picked -> {
                                    this.spawnStem = picked;
                                    this.rebuildWidgets();
                                }
                            )
                        )
                )
                .bounds(left, y, width, 20)
                .build()
        );
        y += 28;
        this.addRenderableWidget(
            new HeightSlider(
                left, y, width - 42, 20, Component.translatable("tectoniclayers.config.overworld_floor"), -2048, -16,
                this.overworldMinYOverride, this.naturalOverworldMinY(), value -> {
                    int candidate = Math.min(value, this.effectiveOverworldMaxY() - 64);
                    this.overworldMinYOverride = candidate;
                }
            )
        );
        this.addRenderableWidget(Button.builder(Component.translatable("tectoniclayers.config.reset"), button -> {
            this.overworldMinYOverride = null;
            this.rebuildWidgets();
        }).bounds(left + width - 36, y, 32, 20).build());
        y += 24;
        this.addRenderableWidget(
            new HeightSlider(
                left, y, width - 42, 20, Component.translatable("tectoniclayers.config.overworld_ceiling"), 128, 2048,
                this.overworldMaxYOverride, this.naturalOverworldMaxY(), value -> {
                    int candidate = Math.max(value, this.effectiveOverworldMinY() + 64);
                    this.overworldMaxYOverride = candidate;
                }
            )
        );
        this.addRenderableWidget(Button.builder(Component.translatable("tectoniclayers.config.reset"), button -> {
            this.overworldMaxYOverride = null;
            this.rebuildWidgets();
        }).bounds(left + width - 36, y, 32, 20).build());
        y += 28;
        this.addRenderableOnly(new StringWidget(left, y, width, 12, Component.translatable("tectoniclayers.config.active_layers"), this.font).alignLeft());
        y += 16;

        for (int i = 0; i < this.stackTopToBottom.size(); i++) {
            ResourceKey<LevelStem> stem = this.stackTopToBottom.get(i);
            boolean isOverworld = stem == LevelStem.OVERWORLD;
            int rowY = y;
            int index = i;
            this.rowPreviews.add(new RowPreview(stem, left + 4, rowY + 3));
            Component rowLabel = Component.translatable("tectoniclayers.config.layer_row", index + 1, displayName(stem));
            if (isOverworld) {
                rowLabel = Component.empty().append(rowLabel).append("  ").append(Component.translatable("tectoniclayers.config.anchor_tag"));
            }
            this.addRenderableWidget(Button.builder(rowLabel, button -> {}).bounds(left + 22, rowY, width - 192, 20).build()).active = false;
            Button up = this.addRenderableWidget(
                Button.builder(Component.translatable("tectoniclayers.config.move_up"), button -> this.move(index, -1)).bounds(left + width - 164, rowY, 50, 20).build()
            );
            up.active = index > 0;
            Button down = this.addRenderableWidget(
                Button.builder(Component.translatable("tectoniclayers.config.move_down"), button -> this.move(index, 1)).bounds(left + width - 110, rowY, 50, 20).build()
            );
            down.active = index < this.stackTopToBottom.size() - 1;
            Button remove = this.addRenderableWidget(
                Button.builder(Component.translatable("tectoniclayers.config.remove"), button -> this.remove(index)).bounds(left + width - 56, rowY, 56, 20).build()
            );
            remove.active = !isOverworld;
            y += 24;
            if (i < this.stackTopToBottom.size() - 1) {
                ResourceKey<LevelStem> upper = this.stackTopToBottom.get(i);
                ResourceKey<LevelStem> lower = this.stackTopToBottom.get(i + 1);
                String key = boundaryKey(upper, lower);
                StackConnectionMode mode = this.boundaryModes.getOrDefault(key, StackConnectionMode.AUTO);
                StackConnectionMode resolved = mode == StackConnectionMode.AUTO ? autoModeFor(upper, lower) : mode;
                this.addRenderableWidget(
                    Button.builder(
                            Component.translatable(
                                "tectoniclayers.config.boundary", shortName(upper), shortName(lower), modeLabel(mode), modeLabel(resolved)
                            ),
                            button -> {
                                this.boundaryModes.put(key, mode.next());
                                this.rebuildWidgets();
                            }
                        )
                        .bounds(left + 16, y, width - 16, 20)
                        .build()
                );
                y += 24;
            }
        }

        int footerY = Math.min(this.height - 30, y + 8);
        this.addButton = this.addRenderableWidget(
            Button.builder(
                    Component.translatable("tectoniclayers.config.add_dimension_button"),
                    button -> Minecraft.getInstance()
                        .setScreen(
                            new StemPickerScreen(
                                this, Component.translatable("tectoniclayers.config.add_dimension"), this.resolveAvailableDimensions(), picked -> {
                                    if (!this.stackTopToBottom.contains(picked)) {
                                        this.stackTopToBottom.add(picked);
                                        this.rebuildWidgets();
                                    }
                                }
                            )
                        )
                )
                .bounds(left, footerY, 180, 20)
                .build()
        );
        this.addButton.active = !this.resolveAvailableDimensions().isEmpty();
        this.addRenderableWidget(
            Button.builder(Component.translatable("tectoniclayers.config.save"), button -> this.saveAndClose()).bounds(left + width - 160, this.height - 28, 75, 20).build()
        );
        this.addRenderableWidget(
            Button.builder(Component.translatable("tectoniclayers.config.cancel"), button -> this.onClose()).bounds(left + width - 80, this.height - 28, 75, 20).build()
        );
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(graphics, mouseX, mouseY, partialTick);
        int left = this.panelLeft() - 12;
        int right = this.panelLeft() + this.panelWidth() + 12;
        int top = 34;
        int bottom = this.height - 36;
        graphics.fill(left, top, right, bottom, -871362025);
        graphics.fill(left, top, right, top + 2, -10835831);
        graphics.drawCenteredString(this.font, Component.translatable("tectoniclayers.config.header"), this.width / 2, 15, 16118248);
        graphics.drawCenteredString(this.font, Component.translatable("tectoniclayers.config.subheader"), this.width / 2, 28, 12043453);

        for (RowPreview preview : this.rowPreviews) {
            graphics.fill(preview.x(), preview.y(), preview.x() + 14, preview.y() + 14, 0xFF000000 | previewColor(preview.stem()));
            graphics.fill(preview.x() + 2, preview.y() + 2, preview.x() + 12, preview.y() + 12, 0xFF000000 | innerPreviewColor(preview.stem()));
        }

        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreen(this.parent);
    }

    private void saveAndClose() {
        List<String> ids = this.stackTopToBottom.stream().map(stem -> stem.location().toString()).toList();
        Map<String, String> serializedModes = new LinkedHashMap<>();

        for (Entry<String, StackConnectionMode> entry : this.boundaryModes.entrySet()) {
            serializedModes.put(entry.getKey(), entry.getValue().name());
        }

        StackConfigStore.StackConfigData saved = new StackConfigStore.StackConfigData(
            ids, this.spawnStem.location().toString(), serializedModes, this.overworldMinYOverride, this.overworldMaxYOverride
        );
        StackConfigStore.save(saved);
        TectonicLayersMod.LOGGER
            .info(
                "Saved stack config from UI: stack={} spawn={} overworldMinOverride={} overworldMaxOverride={}",
                new Object[]{saved.stackTopToBottom(), saved.spawnDimensionId(), saved.overworldMinYOverride(), saved.overworldMaxYOverride()}
            );
        TectonicLayersMod.refreshTectonicHeightConfig();
        this.onClose();
    }

    private void move(int index, int delta) {
        int target = index + delta;
        if (index >= 0 && index < this.stackTopToBottom.size() && target >= 0 && target < this.stackTopToBottom.size()) {
            ResourceKey<LevelStem> stem = this.stackTopToBottom.remove(index);
            this.stackTopToBottom.add(target, stem);
            this.rebuildWidgets();
        }
    }

    private void remove(int index) {
        if (index >= 0 && index < this.stackTopToBottom.size()) {
            ResourceKey<LevelStem> stem = this.stackTopToBottom.get(index);
            if (stem != LevelStem.OVERWORLD) {
                this.stackTopToBottom.remove(index);
                if (!this.stackTopToBottom.contains(this.spawnStem)) {
                    this.spawnStem = this.stackTopToBottom.contains(LevelStem.OVERWORLD) ? LevelStem.OVERWORLD : this.stackTopToBottom.get(0);
                }

                this.pruneBoundaryModes();
                this.rebuildWidgets();
            }
        }
    }

    private void pruneBoundaryModes() {
        Set<String> valid = new LinkedHashSet<>();

        for (int i = 0; i < this.stackTopToBottom.size() - 1; i++) {
            valid.add(boundaryKey(this.stackTopToBottom.get(i), this.stackTopToBottom.get(i + 1)));
        }

        this.boundaryModes.keySet().removeIf(key -> !valid.contains(key));
    }

    private List<ResourceKey<LevelStem>> resolveAvailableDimensions() {
        Set<ResourceKey<LevelStem>> result = new LinkedHashSet<>();
        if (this.createWorldScreen != null) {
            WorldCreationContext settings = this.createWorldScreen.getUiState().getSettings();
            Registry<LevelStem> stemRegistry = settings.datapackDimensions();

            for (ResourceKey<LevelStem> key : stemRegistry.registryKeySet()) {
                LevelStem stem = stemRegistry.get(key);
                if (stem != null && !this.stackTopToBottom.contains(key) && stem.generator() instanceof NoiseBasedChunkGenerator) {
                    result.add(key);
                }
            }
        }

        result.add(LevelStem.END);
        result.add(LevelStem.NETHER);
        result.removeAll(this.stackTopToBottom);
        return result.stream().sorted(Comparator.comparing(key -> key.location().toString())).toList();
    }

    private static String boundaryKey(ResourceKey<LevelStem> upper, ResourceKey<LevelStem> lower) {
        return StackConfigStore.connectionKey(upper.location().toString(), lower.location().toString());
    }

    private int panelLeft() {
        return Math.max(20, this.width / 2 - 250);
    }

    private int panelWidth() {
        return Math.min(500, this.width - 40);
    }

    private int naturalOverworldMinY() {
        return TectonicLayersConfig.configuredOverworldMinY();
    }

    private int naturalOverworldMaxY() {
        return TectonicLayersConfig.configuredOverworldMaxY();
    }

    private int effectiveOverworldMinY() {
        return this.overworldMinYOverride != null ? this.overworldMinYOverride : this.naturalOverworldMinY();
    }

    private int effectiveOverworldMaxY() {
        return this.overworldMaxYOverride != null ? this.overworldMaxYOverride : this.naturalOverworldMaxY();
    }

    private static int previewColor(ResourceKey<LevelStem> stem) {
        if (stem == LevelStem.NETHER) {
            return 5970710;
        } else if (stem == LevelStem.END) {
            return 13617313;
        } else if (stem == LevelStem.OVERWORLD) {
            return 4098619;
        } else {
            return looksLikeVoidDimension(stem) ? 7035530 : 6120551;
        }
    }

    private static int innerPreviewColor(ResourceKey<LevelStem> stem) {
        if (stem == LevelStem.NETHER) {
            return 10697252;
        } else if (stem == LevelStem.END) {
            return 15657151;
        } else if (stem == LevelStem.OVERWORLD) {
            return 8042591;
        } else {
            return looksLikeVoidDimension(stem) ? 10323657 : 10199974;
        }
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static StackConnectionMode autoModeFor(ResourceKey<LevelStem> upper, ResourceKey<LevelStem> lower) {
        return !looksLikeVoidDimension(upper) && !looksLikeVoidDimension(lower) ? StackConnectionMode.CAVES : StackConnectionMode.ISLANDS;
    }

    private static boolean looksLikeVoidDimension(ResourceKey<LevelStem> stem) {
        if (stem == LevelStem.END) {
            return true;
        }

        String id = stem.location().toString().toLowerCase(Locale.ROOT);
        return id.contains("end") || id.contains("aether") || id.contains("void") || id.contains("sky");
    }

    private static Component modeLabel(StackConnectionMode mode) {
        return Component.translatable("tectoniclayers.mode." + mode.name().toLowerCase(Locale.ROOT));
    }

    private static Component displayName(ResourceKey<LevelStem> stem) {
        String id = stem.location().toString();

        return switch (id) {
            case "minecraft:overworld" -> Component.translatable("tectoniclayers.dimension.overworld");
            case "minecraft:the_nether" -> Component.translatable("tectoniclayers.dimension.nether");
            case "minecraft:the_end" -> Component.translatable("tectoniclayers.dimension.end");
            default -> Component.literal(prettify(stem.location()));
        };
    }

    private static Component shortName(ResourceKey<LevelStem> stem) {
        String name = displayName(stem).getString();
        return Component.literal(name.length() > 14 ? name.substring(0, 14) : name);
    }

    private static String prettify(ResourceLocation location) {
        String value = location.getPath().replace('_', ' ').replace('-', ' ');
        String[] words = value.split(" ");
        StringBuilder builder = new StringBuilder();

        for (String word : words) {
            if (!word.isBlank()) {
                if (!builder.isEmpty()) {
                    builder.append(' ');
                }

                builder.append(word.substring(0, 1).toUpperCase(Locale.ROOT));
                builder.append(word.substring(1));
            }
        }

        return builder + " (" + location + ")";
    }

    private static final class HeightSlider extends AbstractSliderButton {
        private final Component label;
        private final int min;
        private final int max;
        private final int natural;
        private final IntConsumer onChange;
        private int current;

        private HeightSlider(int x, int y, int width, int height, Component label, int min, int max, Integer override, int natural, IntConsumer onChange) {
            super(x, y, width, height, Component.empty(), sliderValue(override != null ? override : natural, min, max));
            this.label = label;
            this.min = min;
            this.max = max;
            this.natural = natural;
            this.onChange = onChange;
            this.current = this.snap(override != null ? override : natural);
            this.updateMessage();
        }

        @Override
        protected void updateMessage() {
            Component suffix = this.current == this.natural
                ? Component.translatable("tectoniclayers.config.auto_value", this.natural)
                : Component.literal(Integer.toString(this.current));
            this.setMessage(Component.translatable("tectoniclayers.config.slider", this.label, suffix));
        }

        @Override
        protected void applyValue() {
            this.current = this.snap((int)Math.round(this.min + this.value * (this.max - this.min)));
            this.value = sliderValue(this.current, this.min, this.max);
            this.onChange.accept(this.current);
            this.updateMessage();
        }

        private int snap(int raw) {
            int clamped = TectonicLayersConfigScreen.clamp(raw, this.min, this.max);
            return Math.round(clamped / 16.0F) * 16;
        }

        private static double sliderValue(int value, int min, int max) {
            return max <= min ? 0.0 : (double)(TectonicLayersConfigScreen.clamp(value, min, max) - min) / (max - min);
        }
    }

    private record RowPreview(ResourceKey<LevelStem> stem, int x, int y) {
    }

    private static final class StemPickerScreen extends Screen {
        private final Screen parent;
        private final List<ResourceKey<LevelStem>> choices;
        private final Consumer<ResourceKey<LevelStem>> onPick;

        private StemPickerScreen(Screen parent, Component title, List<ResourceKey<LevelStem>> choices, Consumer<ResourceKey<LevelStem>> onPick) {
            super(title);
            this.parent = parent;
            this.choices = List.copyOf(choices);
            this.onPick = onPick;
        }

        @Override
        protected void init() {
            int left = Math.max(24, this.width / 2 - 180);
            int y = 46;

            for (ResourceKey<LevelStem> choice : this.choices) {
                this.addRenderableWidget(Button.builder(TectonicLayersConfigScreen.displayName(choice), button -> {
                    this.onPick.accept(choice);
                    Minecraft.getInstance().setScreen(this.parent);
                }).bounds(left, y, 360, 20).build());
                y += 24;
            }

            this.addRenderableWidget(
                Button.builder(Component.translatable("tectoniclayers.config.back"), button -> this.onClose())
                    .bounds(this.width / 2 - 50, Math.min(this.height - 28, y + 8), 100, 20)
                    .build()
            );
        }

        @Override
        public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            this.renderBackground(graphics, mouseX, mouseY, partialTick);
            graphics.drawCenteredString(this.font, this.title, this.width / 2, 18, 16777215);
            if (this.choices.isEmpty()) {
                graphics.drawCenteredString(this.font, Component.translatable("tectoniclayers.config.no_more_dimensions"), this.width / 2, 46, 10526880);
            }

            super.render(graphics, mouseX, mouseY, partialTick);
        }

        @Override
        public void onClose() {
            Minecraft.getInstance().setScreen(this.parent);
        }
    }
}
