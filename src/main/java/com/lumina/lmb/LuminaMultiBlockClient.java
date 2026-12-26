package com.lumina.lmb;

import com.lumina.lmb.client.AssemblyScreens;
import com.lumina.lmb.client.ClientStructures;
import com.lumina.lmb.client.FormedModel;
import com.lumina.lmb.client.Projection;
import com.lumina.lmb.client.RecipeLinkClick;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

/** Client side: formed structures change how their blocks are drawn; the builder projects structures. */
public final class LuminaMultiBlockClient {
    private LuminaMultiBlockClient() {}

    static void init() {
        if (ModList.get().isLoaded("ae2")) FMLJavaModLoadingContext.get().getModEventBus().addListener(AssemblyScreens::register);
        FMLJavaModLoadingContext.get().getModEventBus().addListener(FormedModel::onModifyBakingResult);
        FMLJavaModLoadingContext.get().getModEventBus().addListener(FormedModel::onRegisterAdditional);
        MinecraftForge.EVENT_BUS.addListener(ClientStructures::onLoggingOut);
        MinecraftForge.EVENT_BUS.addListener(Projection::onTick);
        MinecraftForge.EVENT_BUS.addListener(Projection::onRender);
        MinecraftForge.EVENT_BUS.addListener(RecipeLinkClick::onMousePressed);
    }
}
