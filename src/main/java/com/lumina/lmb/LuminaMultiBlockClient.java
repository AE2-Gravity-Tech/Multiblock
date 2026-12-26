package com.lumina.lmb;

import com.lumina.lmb.client.AssemblyScreens;
import com.lumina.lmb.client.ClientStructures;
import com.lumina.lmb.client.FormedModel;
import com.lumina.lmb.client.Projection;
import com.lumina.lmb.client.RecipeLinkClick;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;

/** Client side: formed structures change how their blocks are drawn; the builder projects structures. */
@Mod(value = LuminaMultiBlock.MODID, dist = Dist.CLIENT)
public class LuminaMultiBlockClient {
    public LuminaMultiBlockClient(IEventBus modEventBus) {
        if (ModList.get().isLoaded("ae2")) modEventBus.addListener(AssemblyScreens::register);
        modEventBus.addListener(FormedModel::onModifyBakingResult);
        modEventBus.addListener(FormedModel::onRegisterAdditional);
        NeoForge.EVENT_BUS.addListener(ClientStructures::onLoggingOut);
        NeoForge.EVENT_BUS.addListener(Projection::onTick);
        NeoForge.EVENT_BUS.addListener(Projection::onRender);
        NeoForge.EVENT_BUS.addListener(RecipeLinkClick::onMousePressed);
    }
}
