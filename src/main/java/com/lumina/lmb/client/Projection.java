package com.lumina.lmb.client;

import com.lumina.lmb.LuminaMultiBlock;
import com.lumina.lmb.api.Multiblocks;
import com.lumina.lmb.api.RoleBlocks;
import com.lumina.lmb.builder.BuildJob;
import com.lumina.lmb.core.Definition;
import com.lumina.lmb.core.Placement;
import com.lumina.lmb.core.RoleField;
import com.lumina.lmb.core.Transform;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.event.TickEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The projection in the world, the way GregTech does it: sneak-right-click the controller of a structure
 * that has not formed and the whole of it shows for ten seconds, every block in its cell but smaller, so
 * one already placed hides its own. A big one comes in batches, one a tick, from the bottom up, so the
 * game does not stop for it. The same click again steps through the single layers from the bottom
 * up, then the whole again. What is in the way is boxed. All worked out here on the client, from the
 * definition and the loaded blocks; whether it forms stays the server's call.
 */
public final class Projection {
    /** Counted from when the last batch is in. */
    private static final int SHOWN_TICKS = 200;
    /** Ghosts built into one buffer, and one such buffer a tick: the pace the builder places at. */
    private static final int BATCH = BuildJob.BATCH;
    private static final float[] BRIGHT = {1f, 1f, 1f, 1f};
    private static final int[] LIGHTS = {LightTexture.FULL_BRIGHT, LightTexture.FULL_BRIGHT, LightTexture.FULL_BRIGHT, LightTexture.FULL_BRIGHT};
    /** A ghost's size in its cell. */
    private static final float SCALE = 0.8f;
    private static final int ALL = -1;
    /** Gone further from the controller than this, the projection ends. */
    private static final double FORGET = 192;
    /** Orange: where a block is wrong (not told apart from anything by colour alone: it is a box). */
    private static final float BOX_R = 1, BOX_G = 0.6f, BOX_B = 0.1f;

    private record Ghost(BlockPos pos, BlockState state) {
    }

    private static @Nullable BlockPos controller;
    private static @Nullable Level world;
    private static List<BlockPos> wrong = List.of();
    private static int ticksLeft;
    /** all the ghosts to show, in the order they appear; the first {@code built} are in {@code meshes} */
    private static List<Ghost> ghosts = List.of();
    private static int built;
    /** one buffer a batch, from the controller's corner */
    private static final List<VertexBuffer> meshes = new ArrayList<>();
    /** the last one asked for, and which of its layers: asking again for it steps to the next */
    private static @Nullable BlockPos lastController;
    private static int layer = ALL;

    private Projection() {
    }

    /** Sneak-right-click on a controller; a second time on the same one shows the next layer. */
    public static void show(BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null)
            return;
        clear();
        Definition<BlockState> def = definitionOf(mc.level.getBlockState(pos));
        if (def == null)
            return;
        Placement<BlockState> placement = best(def, mc.level, pos, mc.player.getLookAngle());
        if (placement == null)
            return;
        int[] bounds = placement.bounds();
        int height = bounds[4] - bounds[1] + 1;
        if (pos.equals(lastController)) {
            if (++layer >= height)
                layer = ALL;
        } else {
            layer = ALL;
        }
        lastController = pos.immutable();
        controller = lastController;
        world = mc.level;
        ticksLeft = SHOWN_TICKS;

        List<Ghost> found = new ArrayList<>();
        List<BlockPos> badly = new ArrayList<>();
        Level level = mc.level;
        placement.forEachCell((packed, role) -> {
            BlockPos at = BlockPos.of(packed);
            if (layer != ALL && at.getY() - bounds[1] != layer)
                return;
            List<BlockState> blocks = RoleBlocks.of(role);
            if (blocks.isEmpty())
                return;     // a cell that must stay empty is not shown, whatever fills it
            BlockState there = level.getBlockState(at);
            if (role.matcher().test(there) != null)
                return;     // already right: its ghost would be hidden inside it
            if (there.isAir()) {
                found.add(new Ghost(at, blocks.get(0)));
            } else {
                badly.add(at);
            }
        });
        wrong = badly;
        found.sort(Comparator.<Ghost>comparingInt(g -> g.pos().getY()).thenComparingDouble(g -> g.pos().distSqr(pos)));
        ghosts = found;
        mc.player.displayClientMessage(layer == ALL
                ? Component.translatable("lumina_multiblock.projection.all")
                : Component.translatable("lumina_multiblock.projection.layer", layer + 1, height), true);
        LuminaMultiBlock.LOGGER.info("projection of {} at {}: {} to place, {} in the way, layer {}",
                def.id(), pos.toShortString(), found.size(), badly.size(), layer);
    }

    public static void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END)
            return;
        if (controller == null)
            return;
        Minecraft mc = Minecraft.getInstance();
        if (built >= ghosts.size())
            ticksLeft--;
        if (ticksLeft <= 0 || mc.player == null || mc.level != world
                || !controller.closerThan(mc.player.blockPosition(), FORGET)
                || mc.level.isLoaded(controller) && definitionOf(mc.level.getBlockState(controller)) == null)
            clear();
        else if (built < ghosts.size())
            buildBatch();
    }

    private static void clear() {
        controller = null;
        world = null;
        wrong = List.of();
        ghosts = List.of();
        built = 0;
        meshes.forEach(VertexBuffer::close);
        meshes.clear();
    }

    private static @Nullable Definition<BlockState> definitionOf(BlockState state) {
        for (Definition<BlockState> def : Multiblocks.definitions().values())
            if (def.anchorMatches(state))
                return def;
        return null;
    }

    /**
     * The placement closest to built; of equals, the one with the controller nearest its middle (a lone
     * controller may be anywhere in a wall); then the one reaching furthest away from the player.
     */
    private static @Nullable Placement<BlockState> best(Definition<BlockState> def, Level level, BlockPos anchor, Vec3 look) {
        Placement<BlockState> best = null;
        int bestScore = -1;
        double bestOff = 0, bestAway = 0;
        for (int[] params : def.paramCombos()) {
            RoleField<BlockState> field = def.field(params);
            for (Transform transform : def.orientations(field, level.getBlockState(anchor))) {
                Placement<BlockState> p = new Placement<>(def, field, transform, anchor.asLong(), params);
                int[] score = {0};
                p.forEachCell((pos, role) -> {
                    BlockState there = level.getBlockState(BlockPos.of(pos));
                    if (!there.isAir() && role.matcher().test(there) != null)
                        score[0]++;
                });
                int[] b = p.bounds();
                Vec3 middle = new Vec3((b[0] + b[3]) / 2.0 - anchor.getX(), (b[1] + b[4]) / 2.0 - anchor.getY(), (b[2] + b[5]) / 2.0 - anchor.getZ());
                double off = middle.lengthSqr(), away = middle.dot(look);
                if (score[0] > bestScore || score[0] == bestScore && (off < bestOff || off == bestOff && away > bestAway)) {
                    best = p;
                    bestScore = score[0];
                    bestOff = off;
                    bestAway = away;
                }
            }
        }
        return best;
    }

    private static void buildBatch() {
        List<Ghost> batch = ghosts.subList(built, Math.min(ghosts.size(), built + BATCH));
        built += batch.size();
        Minecraft mc = Minecraft.getInstance();
        RandomSource random = RandomSource.create();
        PoseStack pose = new PoseStack();
        BufferBuilder builder = new BufferBuilder(1 << 16);
        builder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.NEW_ENTITY);
        for (Ghost ghost : batch) {
            pose.pushPose();
            pose.translate(ghost.pos().getX() - controller.getX() + 0.5, ghost.pos().getY() - controller.getY() + 0.5,
                    ghost.pos().getZ() - controller.getZ() + 0.5);
            pose.scale(SCALE, SCALE, SCALE);
            pose.translate(-0.5, -0.5, -0.5);
            BakedModel model = mc.getBlockRenderer().getBlockModel(ghost.state());
            // shrunk, they do not touch: no face of one is hidden by the next
            for (Direction side : Direction.values())
                quads(builder, pose, model, ghost.state(), side, random);
            quads(builder, pose, model, ghost.state(), null, random);
            pose.popPose();
        }
        BufferBuilder.RenderedBuffer data = builder.end();
        VertexBuffer mesh = new VertexBuffer(VertexBuffer.Usage.STATIC);
        mesh.bind();
        mesh.upload(data);
        VertexBuffer.unbind();
        meshes.add(mesh);
    }

    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || controller == null)
            return;
        Minecraft mc = Minecraft.getInstance();
        Vec3 cam = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();     // 1.20.1: the view's turn is in this stack (the model-view matrix is still the identity)
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        if (!meshes.isEmpty()) {
            RenderType sheet = Sheets.translucentCullBlockSheet();
            Matrix4f modelView = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(pose.last().pose()).translate((float) (controller.getX() - cam.x),
                    (float) (controller.getY() - cam.y), (float) (controller.getZ() - cam.z));
            sheet.setupRenderState();
            for (VertexBuffer mesh : meshes) {
                mesh.bind();
                mesh.drawWithShader(modelView, RenderSystem.getProjectionMatrix(), RenderSystem.getShader());
            }
            VertexBuffer.unbind();
            sheet.clearRenderState();
        }
        pose.pushPose();
        pose.translate(-cam.x, -cam.y, -cam.z);
        VertexConsumer lines = buffers.getBuffer(RenderType.lines());
        for (BlockPos pos : wrong)
            LevelRenderer.renderLineBox(pose, lines, new AABB(pos).inflate(0.01), BOX_R, BOX_G, BOX_B, 1);
        buffers.endBatch(RenderType.lines());
        pose.popPose();
    }

    private static void quads(VertexConsumer vc, PoseStack pose, BakedModel model, BlockState state, @Nullable Direction side, RandomSource random) {
        random.setSeed(42);
        for (BakedQuad quad : model.getQuads(state, side, random, ModelData.EMPTY, null))
            vc.putBulkData(pose.last(), quad, BRIGHT, 1f, 1f, 1f, 1, LIGHTS, OverlayTexture.NO_OVERLAY, false);
    }
}
