package com.lumina.lmb;

import com.lumina.lmb.api.MultiblockParts;
import com.lumina.lmb.assembly.AssemblyContent;
import com.lumina.lmb.builder.BuilderContent;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.DeferredRegister;

/** The creative tab: the builder, the controllers of all mods' machines, their ports, and with AE2 the assemblies. */
final class LmbTab {
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, LuminaMultiBlock.MODID);

    private LmbTab() {}

    static void register(IEventBus modEventBus) {
        TABS.register("main", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.lumina_multiblock"))
                .icon(() -> BuilderContent.BUILDER.get().getDefaultInstance())
                .displayItems((parameters, output) -> {
                    output.accept(BuilderContent.BUILDER.get());
                    MultiblockParts.forEachController(output::accept);
                    MultiblockParts.forEachPort(output::accept);
                    if (ModList.get().isLoaded("ae2")) AssemblyContent.addToTab(output);
                })
                .build());
        TABS.register(modEventBus);
    }
}
