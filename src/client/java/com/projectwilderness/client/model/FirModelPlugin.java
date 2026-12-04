package com.projectwilderness.client.model;

import com.projectwilderness.WildernessMod;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Function;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.model.loading.v1.PreparableModelLoadingPlugin;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.client.resources.model.SimpleBakedModel;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * Loads the sliced fir meshes (assets/wilderness/meshes/fir_N_lodL.bin, produced by tools/gen_fir_models.py)
 * and supplies a baked model for every "wilderness:block/fir_tree_N_sK" referenced by the blockstates.
 * The LOD is chosen by the Tree Quality setting (LOW/MEDIUM: LOD2, HIGH: LOD1, ULTRA/CINEMATIC: LOD0)
 * and applied on resource reload.
 */
public final class FirModelPlugin {
    private FirModelPlugin() {
    }

    /** A triangle: material (0 bark, 1 branches), 3 vertices of x,y,z,u,v,nx,ny,nz. */
    record Tri(int material, float[] v) {
    }

    /** slices[k] = triangles in layer k of one tree. */
    record TreeMesh(List<List<Tri>> slices) {
    }

    private static final ResourceLocation BARK = WildernessMod.id("block/fir_bark");
    private static final ResourceLocation BRANCHES = WildernessMod.id("block/fir_branches");
    private static final ResourceLocation GRASS = WildernessMod.id("block/grass_blade");

    public static void register() {
        PreparableModelLoadingPlugin.register(FirModelPlugin::load, FirModelPlugin::init);
    }

    /** Every mesh under assets/wilderness/meshes, keyed by file name without extension (e.g. "fir_3_lod1"). */
    private static CompletableFuture<Map<String, TreeMesh>> load(ResourceManager rm, Executor executor) {
        return CompletableFuture.supplyAsync(() -> {
            Map<String, TreeMesh> out = new java.util.HashMap<>();
            Map<ResourceLocation, Resource> found = rm.listResources("meshes", id -> id.getNamespace().equals(WildernessMod.MOD_ID)
                    && id.getPath().endsWith(".bin"));
            for (Map.Entry<ResourceLocation, Resource> e : found.entrySet()) {
                String path = e.getKey().getPath();
                String name = path.substring(path.lastIndexOf('/') + 1, path.length() - 4);
                try (InputStream in = e.getValue().open()) {
                    out.put(name, read(in));
                } catch (IOException ex) {
                    WildernessMod.LOGGER.error("Could not read mesh {}", e.getKey(), ex);
                }
            }
            WildernessMod.LOGGER.info("Loaded {} model meshes", out.size());
            return out;
        }, executor);
    }

    private static List<List<Tri>> lods(Map<String, TreeMesh> meshes, String prefix, int slice) {
        List<List<Tri>> perLod = new ArrayList<>();
        for (int lod = 0; lod < 4; lod++) {
            TreeMesh mesh = meshes.get(prefix + "_lod" + lod);
            perLod.add(mesh != null && slice < mesh.slices().size() ? mesh.slices().get(slice) : List.of());
        }
        return perLod;
    }

    static TreeMesh read(InputStream raw) throws IOException {
        DataInputStream in = new DataInputStream(new java.io.BufferedInputStream(raw));
        byte[] magic = new byte[4];
        in.readFully(magic);
        if (magic[0] != 'W' || magic[1] != 'F') {
            throw new IOException("bad fir mesh header");
        }
        in.readUnsignedShort(); // version
        int slices = in.readUnsignedShort();
        List<List<Tri>> list = new ArrayList<>(slices);
        for (int k = 0; k < slices; k++) {
            int count = in.readInt();
            List<Tri> tris = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                int mat = in.readUnsignedByte();
                float[] v = new float[24];
                for (int j = 0; j < 3; j++) {
                    for (int c = 0; c < 5; c++) {
                        v[j * 8 + c] = Float.float16ToFloat(in.readShort());
                    }
                    for (int c = 0; c < 3; c++) {
                        v[j * 8 + 5 + c] = in.readByte() / 127f;
                    }
                }
                tris.add(new Tri(mat, v));
            }
            list.add(tris);
        }
        return new TreeMesh(list);
    }

    private static void init(Map<String, TreeMesh> meshes, ModelLoadingPlugin.Context ctx) {
        ctx.resolveModel().register(c -> {
            ResourceLocation id = c.id();
            if (!id.getNamespace().equals(WildernessMod.MOD_ID)) {
                return null;
            }
            String path = id.getPath();
            // scanned-blade grass tufts (POLYSCAN grass pack): block/grass_tuft_N, block/tall_grass_tuft_N
            if (path.startsWith("block/tall_grass_tuft_")) {
                String v = path.substring("block/tall_grass_tuft_".length());
                return new SliceModel(lods(meshes, "tall_grass_" + v, 0), GRASS, GRASS, 0, FirLodTracker.Kind.GRASS);
            }
            if (path.startsWith("block/grass_tuft_")) {
                String v = path.substring("block/grass_tuft_".length());
                return new SliceModel(lods(meshes, "grass_" + v, 0), GRASS, GRASS, 0, FirLodTracker.Kind.GRASS);
            }
            if (!path.startsWith("block/fir_tree_")) {
                return null;
            }
            // block/fir_tree_<t>_s<k>
            String[] p = id.getPath().substring("block/fir_tree_".length()).split("_s");
            if (p.length != 2) {
                return null;
            }
            int t = Integer.parseInt(p[0]);
            int k = Integer.parseInt(p[1]);
            return new SliceModel(lods(meshes, "fir_" + t, k), BRANCHES, WildernessMod.id("block/fir_billboard_" + t), -1,
                    FirLodTracker.Kind.TREE);
        });
    }

    /** Unbaked model for one slice. */
    /** Unbaked model for one slice; material 0 = bark, 1 = foliage sprite, 2 = billboard sprite. */
    static final class SliceModel implements UnbakedModel {
        private final List<List<Tri>> lods;
        private final ResourceLocation foliage;
        private final ResourceLocation billboardId;
        private final int tint;
        private final FirLodTracker.Kind kind;

        SliceModel(List<List<Tri>> lods, ResourceLocation foliage, ResourceLocation billboard, int tint, FirLodTracker.Kind kind) {
            this.lods = lods;
            this.foliage = foliage;
            this.billboardId = billboard;
            this.tint = tint;
            this.kind = kind;
        }

        @Override
        public Collection<ResourceLocation> getDependencies() {
            return List.of();
        }

        @Override
        public void resolveParents(Function<ResourceLocation, UnbakedModel> resolver) {
        }

        @Override
        public BakedModel bake(ModelBaker baker, Function<Material, TextureAtlasSprite> sprites, ModelState state) {
            TextureAtlasSprite bark = sprites.apply(new Material(TextureAtlas.LOCATION_BLOCKS, BARK));
            TextureAtlasSprite branches = sprites.apply(new Material(TextureAtlas.LOCATION_BLOCKS, foliage));
            TextureAtlasSprite billboard = sprites.apply(new Material(TextureAtlas.LOCATION_BLOCKS, billboardId));
            Map<Direction, List<BakedQuad>> culled = new EnumMap<>(Direction.class);
            for (Direction d : Direction.values()) {
                culled.put(d, List.of());
            }
            BakedModel[] baked = new BakedModel[lods.size()];
            for (int lod = 0; lod < lods.size(); lod++) {
                List<Tri> tris = lods.get(lod);
                List<BakedQuad> quads = new ArrayList<>(tris.size() * 2);
                for (Tri t : tris) {
                    TextureAtlasSprite s = t.material() == 0 ? bark : t.material() == 1 ? branches : billboard;
                    quads.add(quad(t.v(), s, false, tint));
                    if (t.material() != 0) {
                        // needle cards, grass blades and billboards are double sided
                        quads.add(quad(t.v(), s, true, tint));
                    }
                }
                baked[lod] = new SimpleBakedModel(quads, culled, false, true, false, kind == FirLodTracker.Kind.GRASS ? branches : bark,
                        ItemTransforms.NO_TRANSFORMS, ItemOverrides.EMPTY);
            }
            return new FirLodModel(baked, kind);
        }

        private static BakedQuad quad(float[] v, TextureAtlasSprite sprite, boolean flip, int tint) {
            int[] order = flip ? new int[]{0, 2, 1, 1} : new int[]{0, 1, 2, 2};
            int[] data = new int[32];
            float sign = flip ? -1f : 1f;
            // face normal from geometry, for Direction (vanilla shading/culling hints)
            float ax = v[8] - v[0], ay = v[9] - v[1], az = v[10] - v[2];
            float bx = v[16] - v[0], by = v[17] - v[1], bz = v[18] - v[2];
            float nx = (ay * bz - az * by) * sign, ny = (az * bx - ax * bz) * sign, nz = (ax * by - ay * bx) * sign;
            Direction dir = Direction.getNearest(nx, ny, nz);
            float u0 = sprite.getU0(), u1 = sprite.getU1(), v0 = sprite.getV0(), v1 = sprite.getV1();
            for (int i = 0; i < 4; i++) {
                int src = order[i] * 8;
                int o = i * 8;
                data[o] = Float.floatToRawIntBits(v[src]);
                data[o + 1] = Float.floatToRawIntBits(v[src + 1]);
                data[o + 2] = Float.floatToRawIntBits(v[src + 2]);
                data[o + 3] = -1;
                float u = v[src + 3] - (float) Math.floor(v[src + 3]);
                float w = v[src + 4] - (float) Math.floor(v[src + 4]);
                data[o + 4] = Float.floatToRawIntBits(u0 + (u1 - u0) * u);
                data[o + 5] = Float.floatToRawIntBits(v0 + (v1 - v0) * w);
                data[o + 6] = 0;
                int px = (int) (v[src + 5] * 127f * sign) & 0xFF;
                int py = (int) (v[src + 6] * 127f * sign) & 0xFF;
                int pz = (int) (v[src + 7] * 127f * sign) & 0xFF;
                data[o + 7] = px | py << 8 | pz << 16;
            }
            return new BakedQuad(data, tint, dir, sprite, true);
        }
    }
}
