package com.lumina.lmb.world;

import com.lumina.lmb.api.Multiblocks;
import com.lumina.lmb.builder.BuilderContent;
import com.lumina.lmb.client.ClientStructures;
import com.lumina.lmb.client.Projection;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.InteractionHand;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;

/** Empty-handed sneak-right-click on an unformed structure's controller shows its projection ({@code client.Projection}). */
public final class ProjectionClick {
    private ProjectionClick() {
    }

    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        if (!player.isShiftKeyDown() || event.getHand() != InteractionHand.MAIN_HAND)
            return;
        // anything in the hand keeps what it does (a wrench takes the block down, the builder builds)
        if (!player.getMainHandItem().isEmpty() || player.getOffhandItem().is(BuilderContent.BUILDER.get()))
            return;
        BlockState state = event.getLevel().getBlockState(event.getPos());
        if (Multiblocks.definitions().values().stream().noneMatch(def -> def.anchorMatches(state)))
            return;
        // formed, there is nothing left to show: the click does what it always does
        if (isFormed(event.getLevel(), event.getPos()))
            return;
        if (event.getLevel().isClientSide())
            Projection.show(event.getPos());
        // only the projection, not the controller's screen
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
    }

    private static boolean isFormed(Level level, BlockPos pos) {
        if (!(level instanceof ServerLevel server))
            return ClientStructures.isFormed(pos.asLong());
        var structure = Multiblocks.at(server, pos);
        return structure != null && structure.isFormed();
    }
}
