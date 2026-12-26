package com.lumina.lmb.client;

import com.lumina.lmb.assembly.AssemblyContent;

import appeng.init.client.InitScreens;

import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

/** The assemblies' screens. Only touched when AE2 is there. */
public final class AssemblyScreens {
    private AssemblyScreens() {
    }

    public static void register(RegisterMenuScreensEvent event) {
        InitScreens.register(event, AssemblyContent.PATTERN_MENU.get(), PatternAssemblyScreen::new, "/screens/lmb_pattern_assembly.json");
        InitScreens.register(event, AssemblyContent.STOCK_MENU.get(), StockAssemblyScreen::new, "/screens/lmb_stock_assembly.json");
    }
}
