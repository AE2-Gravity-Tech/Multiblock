package com.lumina.lmb.client;

import com.lumina.lmb.assembly.AssemblyContent;

import appeng.init.client.InitScreens;

import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/** The assemblies' screens. Only touched when AE2 is there. */
public final class AssemblyScreens {
    private AssemblyScreens() {
    }

    public static void register(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            InitScreens.register(AssemblyContent.PATTERN_MENU.get(), PatternAssemblyScreen::new, "/screens/lmb_pattern_assembly.json");
            InitScreens.register(AssemblyContent.STOCK_MENU.get(), StockAssemblyScreen::new, "/screens/lmb_stock_assembly.json");
        });
    }
}
