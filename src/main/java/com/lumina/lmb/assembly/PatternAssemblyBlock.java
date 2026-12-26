package com.lumina.lmb.assembly;

import appeng.block.AEBaseEntityBlock;
import appeng.menu.MenuOpener;
import appeng.menu.locator.MenuLocators;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** The pattern assembly of multiblock machines ({@link PatternAssemblyBlockEntity}). */
public class PatternAssemblyBlock extends AEBaseEntityBlock<PatternAssemblyBlockEntity> {
    public PatternAssemblyBlock(Properties properties) {
        super(properties);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && level instanceof ServerLevel server && level.getBlockEntity(pos) instanceof PatternAssemblyBlockEntity assembly) {
            assembly.dropContents(server, pos);
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof PatternAssemblyBlockEntity assembly) {
            MenuOpener.open(AssemblyContent.PATTERN_MENU.get(), player, MenuLocators.forBlockEntity(assembly));
        }
        return InteractionResult.SUCCESS;
    }
}
