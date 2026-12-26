package com.lumina.lmb.assembly;

import com.lumina.lmb.LuminaMultiBlock;
import com.lumina.lmb.api.FormedLooks;

import appeng.blockentity.AEBaseBlockEntity;
import appeng.menu.implementations.MenuTypeBuilder;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

/** The pattern assembly and the stock assembly. Only touched when AE2 is there: they are blocks of its networks. */
public final class AssemblyContent {
    /** The kinds of the two among a structure's members. */
    public static final String PATTERN_KIND = LuminaMultiBlock.MODID + ":pattern_assembly", STOCK_KIND = LuminaMultiBlock.MODID + ":stock_assembly";

    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(Registries.BLOCK, LuminaMultiBlock.MODID);
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM, LuminaMultiBlock.MODID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, LuminaMultiBlock.MODID);
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, LuminaMultiBlock.MODID);

    public static final RegistryObject<PatternAssemblyBlock> PATTERN = BLOCKS.register("pattern_assembly", () -> new PatternAssemblyBlock(metal()));
    public static final RegistryObject<StockAssemblyBlock> STOCK = BLOCKS.register("stock_assembly", () -> new StockAssemblyBlock(metal()));
    private static final RegistryObject<BlockItem> PATTERN_ITEM = ITEMS.register("pattern_assembly", () -> new BlockItem(PATTERN.get(), new Item.Properties()));
    private static final RegistryObject<BlockItem> STOCK_ITEM = ITEMS.register("stock_assembly", () -> new BlockItem(STOCK.get(), new Item.Properties()));

    static final RegistryObject<BlockEntityType<PatternAssemblyBlockEntity>> PATTERN_ENTITY = ENTITIES.register("pattern_assembly", () -> {
        var type = BlockEntityType.Builder.of(PatternAssemblyBlockEntity::new, PATTERN.get()).build(null);
        PATTERN.get().setBlockEntity(PatternAssemblyBlockEntity.class, type, null, PatternAssemblyBlockEntity::serverTick);
        AEBaseBlockEntity.registerBlockEntityItem(type, PATTERN.get().asItem());
        return type;
    });
    static final RegistryObject<BlockEntityType<StockAssemblyBlockEntity>> STOCK_ENTITY = ENTITIES.register("stock_assembly", () -> {
        var type = BlockEntityType.Builder.of(StockAssemblyBlockEntity::new, STOCK.get()).build(null);
        STOCK.get().setBlockEntity(StockAssemblyBlockEntity.class, type, null, StockAssemblyBlockEntity::serverTick);
        AEBaseBlockEntity.registerBlockEntityItem(type, STOCK.get().asItem());
        return type;
    });

    public static final RegistryObject<MenuType<PatternAssemblyMenu>> PATTERN_MENU = MENUS.register("pattern_assembly",
            () -> MenuTypeBuilder.create(PatternAssemblyMenu::new, PatternAssemblyBlockEntity.class)
                    .build("lmb_pattern_assembly"));
    public static final RegistryObject<MenuType<StockAssemblyMenu>> STOCK_MENU = MENUS.register("stock_assembly",
            () -> MenuTypeBuilder.create(StockAssemblyMenu::new, StockAssemblyBlockEntity.class)
                    .build("lmb_stock_assembly"));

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
        FormedLooks.hatch(PATTERN, new ResourceLocation(LuminaMultiBlock.MODID, "block/pattern_assembly_overlay"));
        FormedLooks.hatch(STOCK, new ResourceLocation(LuminaMultiBlock.MODID, "block/stock_assembly_overlay"));
    }

    public static void addToTab(CreativeModeTab.Output output) {
        output.accept(PATTERN_ITEM.get());
        output.accept(STOCK_ITEM.get());
    }
}
