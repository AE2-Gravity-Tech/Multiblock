package com.lumina.lmb.assembly;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import org.jetbrains.annotations.Nullable;

import com.lumina.lmb.api.Multiblocks;
import com.lumina.lmb.core.Instance;

import appeng.api.networking.GridHelper;
import appeng.api.networking.IGridConnection;
import appeng.api.networking.IGridNode;
import appeng.api.networking.pathing.ControllerState;
import appeng.me.helpers.IGridConnectedBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Joins an assembly to the other parts (the hatches with a grid node) of the complete machines it is in, so that one cable to any of
 * them is enough. Two networks that each have an ME controller stay apart: joined, both would stop.
 */
final class PartLinks {
    private final Map<BlockPos, IGridConnection> links = new HashMap<>();

    /** Several times a second. The links go by themselves when a node does. */
    void update(ServerLevel level, BlockPos self, @Nullable IGridNode own) {
        if (own == null) {
            links.clear();
            return;
        }
        Set<BlockPos> wanted = new HashSet<>();
        for (Instance<BlockState> machine : Multiblocks.owners(level, self))
            if (machine.isFormed())
                addParts(level, machine, wanted);
        wanted.remove(self);

        // a second controller was cabled up after the link was made
        boolean conflict = !links.isEmpty() && controllers(own) == ControllerState.CONTROLLER_CONFLICT;
        links.entrySet().removeIf(e -> {
            IGridConnection link = e.getValue();
            boolean alive = link.a().getConnections().contains(link);
            if (alive && !conflict && wanted.contains(e.getKey()))
                return false;
            if (alive)
                link.destroy();
            return true;
        });
        if (conflict)
            return;     // what is left on either side is only known a tick later

        for (BlockPos part : wanted) {
            IGridNode other = nodeAt(level, part);
            // neighbours join by themselves, and AE2 does not take a second connection between the same two
            if (other != null && other.getGrid() != own.getGrid() && part.distManhattan(self) > 1 && mayJoin(own, other))
                links.put(part, GridHelper.createConnection(own, other));
        }
    }

    /** All parts that are no assemblies, for those do not link themselves, and one assembly, the same for all. */
    private static void addParts(ServerLevel level, Instance<BlockState> machine, Set<BlockPos> parts) {
        BlockPos first = null;
        for (String kind : machine.definition().hatchKinds())
            for (long at : machine.members(kind)) {
                BlockPos pos = BlockPos.of(at);
                if (nodeAt(level, pos) == null)
                    continue;
                if (!(level.getBlockEntity(pos) instanceof AssemblyBlockEntity))
                    parts.add(pos);
                else if (first == null || pos.compareTo(first) < 0)
                    first = pos;
            }
        if (first != null)
            parts.add(first);
    }

    private static @Nullable IGridNode nodeAt(ServerLevel level, BlockPos pos) {
        return level.isLoaded(pos) && level.getBlockEntity(pos) instanceof IGridConnectedBlockEntity part ? part.getMainNode().getNode() : null;
    }

    private static boolean mayJoin(IGridNode a, IGridNode b) {
        ControllerState one = controllers(a), two = controllers(b);
        return one != ControllerState.CONTROLLER_CONFLICT && two != ControllerState.CONTROLLER_CONFLICT
                && (one == ControllerState.NO_CONTROLLER || two == ControllerState.NO_CONTROLLER);
    }

    private static ControllerState controllers(IGridNode node) {
        return node.getGrid().getPathingService().getControllerState();
    }
}
