package com.lumina.lmb.assembly;

import com.lumina.lmb.LuminaMultiBlock;
import com.lumina.lmb.api.FormedLooks;

import appeng.api.AECapabilities;
import appeng.blockentity.AEBaseBlockEntity;
import appeng.menu.implementations.MenuTypeBuilder;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** The pattern assembly and the stock assembly. Only touched when AE2 is there: they are blocks of its networks. */
public final class AssemblyContent {
    /** The kinds of the two among a structure's members. */
    public static final String PATTERN_KIND = LuminaMultiBlock.MODID + ":pattern_assembly", STOCK_KIND = LuminaMultiBlock.MODID + ":stock_assembly";

    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(LuminaMultiBlock.MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(LuminaMultiBlock.MODID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, LuminaMultiBlock.MODID);
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, LuminaMultiBlock.MODID);

    public static final DeferredBlock<PatternAssemblyBlock> PATTERN = BLOCKS.registerBlock("pattern_assembly", PatternAssemblyBlock::new, metal());
    public static final DeferredBlock<StockAssemblyBlock> STOCK = BLOCKS.registerBlock("stock_assembly", StockAssemblyBlock::new, metal());
    private static final DeferredItem<BlockItem> PATTERN_ITEM = ITEMS.registerSimpleBlockItem("pattern_assembly", PATTERN);
    private static final DeferredItem<BlockItem> STOCK_ITEM = ITEMS.registerSimpleBlockItem("stock_assembly", STOCK);

    static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PatternAssemblyBlockEntity>> PATTERN_ENTITY = ENTITIES.register("pattern_assembly", () -> {
        var type = BlockEntityType.Builder.of(PatternAssemblyBlockEntity::new, PATTERN.get()).build(null);
        PATTERN.get().setBlockEntity(PatternAssemblyBlockEntity.class, type, null, PatternAssemblyBlockEntity::serverTick);
        AEBaseBlockEntity.registerBlockEntityItem(type, PATTERN.get().asItem());
        return type;
    });
    static final DeferredHolder<BlockEntityType<?>, BlockEntityType<StockAssemblyBlockEntity>> STOCK_ENTITY = ENTITIES.register("stock_assembly", () -> {
        var type = BlockEntityType.Builder.of(StockAssemblyBlockEntity::new, STOCK.get()).build(null);
        STOCK.get().setBlockEntity(StockAssemblyBlockEntity.class, type, null, StockAssemblyBlockEntity::serverTick);
        AEBaseBlockEntity.registerBlockEntityItem(type, STOCK.get().asItem());
        return type;
    });

    public static final DeferredHolder<MenuType<?>, MenuType<PatternAssemblyMenu>> PATTERN_MENU = MENUS.register("pattern_assembly",
            () -> MenuTypeBuilder.create(PatternAssemblyMenu::new, PatternAssemblyBlockEntity.class)
                    .buildUnregistered(ResourceLocation.fromNamespaceAndPath(LuminaMultiBlock.MODID, "pattern_assembly")));
    public static final DeferredHolder<MenuType<?>, MenuType<StockAssemblyMenu>> STOCK_MENU = MENUS.register("stock_assembly",
            () -> MenuTypeBuilder.create(StockAssemblyMenu::new, StockAssemblyBlockEntity.class)
                    .buildUnregistered(ResourceLocation.fromNamespaceAndPath(LuminaMultiBlock.MODID, "stock_assembly")));

    private AssemblyContent() {
    }

    private static BlockBehaviour.Properties metal() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2.2f, 11f).sound(SoundType.METAL);
    }

    public static void register(IEventBus modEventBus) {
        BLOCKS.register(modEventBus);
        ITEMS.register(modEventBus);
        ENTITIES.register(modEventBus);
        MENUS.register(modEventBus);
        FormedLooks.hatch(PATTERN, ResourceLocation.fromNamespaceAndPath(LuminaMultiBlock.MODID, "block/pattern_assembly_overlay"));
        FormedLooks.hatch(STOCK, ResourceLocation.fromNamespaceAndPath(LuminaMultiBlock.MODID, "block/stock_assembly_overlay"));
        modEventBus.addListener(AssemblyContent::registerCapabilities);
    }

    /** ME cables find the block's network node through this. */
    private static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST, PATTERN_ENTITY.get(), (be, ctx) -> be);
        event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST, STOCK_ENTITY.get(), (be, ctx) -> be);
    }

    public static void addToTab(CreativeModeTab.Output output) {
        output.accept(PATTERN_ITEM.get());
        output.accept(STOCK_ITEM.get());
    }
}
