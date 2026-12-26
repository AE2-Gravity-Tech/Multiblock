package com.lumina.lmb.assembly;

import appeng.block.AEBaseEntityBlock;
import appeng.menu.MenuOpener;
import appeng.menu.locator.MenuLocators;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** The stock assembly of multiblock machines ({@link StockAssemblyBlockEntity}). */
public class StockAssemblyBlock extends AEBaseEntityBlock<StockAssemblyBlockEntity> {
    public StockAssemblyBlock(Properties properties) {
        super(properties);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && level instanceof ServerLevel server && level.getBlockEntity(pos) instanceof StockAssemblyBlockEntity assembly) {
            assembly.dropContents(server, pos);
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        // AE2's part: the memory card
        InteractionResult card = super.use(state, level, pos, player, hand, hit);
        if (card != InteractionResult.PASS)
            return card;
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof StockAssemblyBlockEntity assembly) {
            MenuOpener.open(AssemblyContent.STOCK_MENU.get(), player, MenuLocators.forBlockEntity(assembly));
        }
        return InteractionResult.SUCCESS;
    }
}
