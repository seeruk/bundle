package dev.seeruk.bundle.resourcezones.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import dev.seeruk.bundle.resourcezones.boundary.BoundarySegment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.WorldBorderRenderer;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.texture.TextureHandle;
import net.minecraft.util.ARGB;
import net.minecraft.util.Util;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.jspecify.annotations.Nullable;

import java.util.Collections;
import java.util.List;

/**
 * Renders resource zone walls and uncommitted edit previews using Vanilla's world border pipeline
 * and forcefield texture, caching each layer's geometry in a {@link GpuBuffer} so frames only draw
 * pre-built quads.
 *
 * <p>Each layer uses a distinct inward offset from the chunk edge to prevent z-fighting with flush
 * blocks and between overlapping zone and edit preview walls:
 * <ul>
 *     <li>Saved zones: {@code 0.01} blocks inward (matching {@link WorldBorderRenderer})</li>
 *     <li>Added previews: {@code 0.02} blocks inward</li>
 *     <li>Removed previews: {@code 0.03} blocks inward</li>
 * </ul>
 */
public final class ZoneBoundaryRenderer implements AutoCloseable {
    private static final float ZONE_OFFSET = 0.01F;
    private static final float ADDED_OFFSET = 0.02F;
    private static final float REMOVED_OFFSET = 0.03F;

    private static final float ZONE_ALPHA = 0.45F;
    private static final float PREVIEW_ALPHA = 0.60F;

    private static final long SCROLL_PERIOD_MS = 4000L;

    private final RenderSystem.AutoStorageIndexBuffer indices = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
    private final LayerMesh zoneMesh = new LayerMesh("Resource zones vertex buffer", ZONE_OFFSET, ZONE_ALPHA);
    private final LayerMesh addedMesh = new LayerMesh("Resource zone adds vertex buffer", ADDED_OFFSET, PREVIEW_ALPHA);
    private final LayerMesh removedMesh = new LayerMesh("Resource zone removes vertex buffer", REMOVED_OFFSET, PREVIEW_ALPHA);

    private int lastVersion = -1;
    private int lastMinY = Integer.MIN_VALUE;
    private int lastMaxY = Integer.MIN_VALUE;
    private @Nullable TextureHandle texture;

    public void prepare() {
        final var minecraft = Minecraft.getInstance();
        final var level = minecraft.level;
        if (level == null) {
            return;
        }

        final var snapshot = ZoneBoundaryState.current();
        final var minY = level.getMinY();
        final var maxY = level.getMaxY() + 1;
        if (snapshot.version() != lastVersion || minY != lastMinY || maxY != lastMaxY) {
            zoneMesh.rebuild(snapshot.zoneSegments(), snapshot.zoneColour(), minY, maxY);
            addedMesh.rebuild(snapshot.addedSegments(), snapshot.addedColour(), minY, maxY);
            removedMesh.rebuild(snapshot.removedSegments(), snapshot.removedColour(), minY, maxY);
            lastVersion = snapshot.version();
            lastMinY = minY;
            lastMaxY = maxY;
        }

        var maxQuads = 0;
        if (snapshot.showZones()) {
            maxQuads = Math.max(maxQuads, zoneMesh.quadCount);
        }
        if (snapshot.showAdded()) {
            maxQuads = Math.max(maxQuads, addedMesh.quadCount);
        }
        if (snapshot.showRemoved()) {
            maxQuads = Math.max(maxQuads, removedMesh.quadCount);
        }

        if (maxQuads == 0) {
            return;
        }

        indices.requestIndexCount(maxQuads * 6);
        texture = minecraft.getTextureManager().getTexture(WorldBorderRenderer.FORCEFIELD_LOCATION);
    }

    public void render(RenderPass renderPass, Vec3 cameraPos, @Nullable OitStage oitStage) {
        final var snapshot = ZoneBoundaryState.current();
        final var drawZones = snapshot.showZones() && zoneMesh.hasGeometry();
        final var drawAdded = snapshot.showAdded() && addedMesh.hasGeometry();
        final var drawRemoved = snapshot.showRemoved() && removedMesh.hasGeometry();
        if ((!drawZones && !drawAdded && !drawRemoved) || texture == null) {
            return;
        }

        final var pipeline = RenderPipelines.worldBorder(oitStage);
        final var indexBuffer = indices.getBuffer();
        final var scroll = (float) (Util.getMillis() % SCROLL_PERIOD_MS) / SCROLL_PERIOD_MS;

        renderPass.pushDebugGroup(() -> "Resource Zones");
        renderPass.setPipeline(RenderSystem.getCompiledPipeline(pipeline, renderPass.activeSubpass()));
        RenderSystem.bindDefaultUniforms(renderPass);
        renderPass.setIndexBuffer(indexBuffer, indices.type());
        renderPass.setUniform("Sampler0", texture.textureView(), texture.sampler());

        if (drawZones) {
            drawLayer(zoneMesh, renderPass, cameraPos, scroll);
        }
        if (drawAdded) {
            drawLayer(addedMesh, renderPass, cameraPos, scroll);
        }
        if (drawRemoved) {
            drawLayer(removedMesh, renderPass, cameraPos, scroll);
        }

        renderPass.popDebugGroup();
    }

    private void drawLayer(LayerMesh mesh, RenderPass renderPass, Vec3 cameraPos, float scroll) {
        final var transforms = dynamicTransforms(mesh, cameraPos, scroll);
        renderPass.setUniform("DynamicTransforms", transforms);
        renderPass.setVertexBuffer(0, mesh.buffer.slice());
        renderPass.drawMultipleIndexed(
            List.of(new RenderPass.Draw<>(0, mesh.quadCount * 6, 0)),
            Collections.emptyList(),
            this
        );
    }

    private static GpuBufferSlice dynamicTransforms(LayerMesh mesh, Vec3 cameraPos, float scroll) {
        final var red = ARGB.red(mesh.colour) / 255.0F;
        final var green = ARGB.green(mesh.colour) / 255.0F;
        final var blue = ARGB.blue(mesh.colour) / 255.0F;
        return RenderSystem.getDynamicUniforms().writeTransform(
            RenderSystem.getModelViewMatrixCopy(),
            new Vector4f(red, green, blue, mesh.alpha),
            new Vector3f((float) (mesh.originX - cameraPos.x), (float) (-cameraPos.y), (float) (mesh.originZ - cameraPos.z)),
            new Matrix4f().translation(scroll, scroll, 0.0F)
        );
    }

    @Override
    public void close() {
        zoneMesh.close();
        addedMesh.close();
        removedMesh.close();
    }

    private static final class LayerMesh implements AutoCloseable {
        private final String label;
        private final float offset;
        private final float alpha;

        private @Nullable GpuBuffer buffer;
        private int quadCount;
        private int colour;
        private int originX;
        private int originZ;

        private LayerMesh(String label, float offset, float alpha) {
            this.label = label;
            this.offset = offset;
            this.alpha = alpha;
        }

        boolean hasGeometry() {
            return buffer != null && quadCount > 0;
        }

        void rebuild(List<BoundarySegment> segments, int colour, int minY, int maxY) {
            this.colour = colour;
            close();
            if (segments.isEmpty()) {
                return;
            }

            var minX = Integer.MAX_VALUE;
            var minZ = Integer.MAX_VALUE;
            for (final var segment : segments) {
                minX = Math.min(minX, Math.min(segment.x1(), segment.x2()));
                minZ = Math.min(minZ, Math.min(segment.z1(), segment.z2()));
            }
            originX = minX;
            originZ = minZ;

            final var height = (float) (maxY - minY);
            final var v1 = height / 2.0F;
            final var vertexSize = DefaultVertexFormat.POSITION_TEX.getVertexSize();

            try (var byteBuffer = ByteBufferBuilder.exactlySized(vertexSize * 4 * segments.size())) {
                final var builder = new BufferBuilder(byteBuffer, PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_TEX);
                for (final var segment : segments) {
                    emitSegment(builder, segment, minY, maxY, v1);
                }

                try (MeshData meshData = builder.buildOrThrow()) {
                    final var vertices = meshData.vertexBuffer();
                    buffer = RenderSystem.getDevice().createBuffer(
                        () -> label,
                        GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_COPY_DST,
                        vertices.remaining()
                    );
                    RenderSystem.getDevice().createCommandEncoder().writeToBuffer(buffer.slice(), vertices);
                    quadCount = segments.size();
                }
            }
        }

        private void emitSegment(BufferBuilder builder, BoundarySegment segment, int minY, int maxY, float v1) {
            final var u1 = segment.length() / 2.0F;
            final var x1 = (float) (segment.x1() - originX);
            final var z1 = (float) (segment.z1() - originZ);
            final var x2 = (float) (segment.x2() - originX);
            final var z2 = (float) (segment.z2() - originZ);

            // Push each wall inward from the chunk boundary along the opposite of its outward facing
            final var ox = -segment.facing().getStepX() * offset;
            final var oz = -segment.facing().getStepZ() * offset;

            builder.addVertex(x1 + ox, minY, z1 + oz).setUv(0.0F, 0.0F);
            builder.addVertex(x2 + ox, minY, z2 + oz).setUv(u1, 0.0F);
            builder.addVertex(x2 + ox, maxY, z2 + oz).setUv(u1, v1);
            builder.addVertex(x1 + ox, maxY, z1 + oz).setUv(0.0F, v1);
        }

        @Override
        public void close() {
            if (buffer != null) {
                buffer.close();
                buffer = null;
            }
            quadCount = 0;
        }
    }
}
