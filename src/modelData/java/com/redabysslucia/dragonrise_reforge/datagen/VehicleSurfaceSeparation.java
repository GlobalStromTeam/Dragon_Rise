package com.redabysslucia.dragonrise_reforge.datagen;

import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.baked.BakedBedrockModel;
import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.baked.BakedBoneDefinition;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** 只在构建时运行。SBM 的烘焙坐标以方块为单位，写回 geo 时换算为模型像素。 */
public final class VehicleSurfaceSeparation {
    // 距离均以方块计。角度用法线夹角的正弦平方判断，兼顾同向和反向的双面材质。
    private static final float PLANE_EPS = 0.00015f;
    private static final float EDGE_EPS = 0.000002f;
    private static final float PARALLEL_EPS_SQUARED = 4e-8f;
    static final double MODEL_STEP = 0.004;
    static final float STEP = (float) MODEL_STEP / 16;
    private static final int MAX_LAYERS = 16;
    private static final float MAX_SHIFT = STEP * MAX_LAYERS;
    private static final float RANGE = MAX_SHIFT * 2 + PLANE_EPS;

    // 以烘焙数组的身份和顶点起点定位原面，避免按坐标匹配时混淆共面件。
    private final Map<float[], Vector3f[]> offsets = new IdentityHashMap<>();

    Vector3f[] offsets(float[] positions) {
        return offsets.get(positions);
    }

    public static int apply(BakedBedrockModel model) {
        return new VehicleSurfaceSeparation().separateModel(model);
    }

    int separateModel(BakedBedrockModel model) {
        offsets.clear();
        var pose = model.createInstance();
        var bones = model.bones();
        var faces = new ArrayList<Face>();
        int moved = 0;
        for (var chunk : model.chunks()) {
            int bone = chunk.attachBoneIndex();
            if (hidden(bones, bone)) continue;
            // 链节在绑定姿态下会堆在同一点，运行时由履带路径逐节放置。
            String name = bone < 0 ? "" : bones[bone].name();
            boolean link = name.startsWith("trackRot") || name.startsWith("trackMov");
            List<Face> group = link ? new ArrayList<>() : faces;
            Matrix4f transform = pose.getGlobalTransform(bone);
            collect(group, transform, chunk.quads().positions(), false);
            collect(group, transform, chunk.vertices().positions(), true);
            if (link) moved += separate(group);
        }
        return moved + separate(faces);
    }

    private static boolean hidden(BakedBoneDefinition[] bones, int bone) {
        for (int i = bone; i >= 0; i = bones[i].parentIndex()) {
            String n = bones[i].name();
            if (n.toLowerCase(Locale.ROOT).contains("obb") || n.startsWith("flare") || n.startsWith("dummy_")
                    || n.startsWith("PointL") || n.startsWith("PointR") || n.equals("waterMask")
                    || n.equalsIgnoreCase("wheel_armor_left") || n.equalsIgnoreCase("wheel_armor_right")
                    || n.contains("_dogTag_")) return true;
        }
        return false;
    }

    private static void collect(List<Face> faces, Matrix4f transform, float[] positions, boolean mesh) {
        for (int start = 0; start < positions.length;) {
            int stride = mesh ? 9 : 12;
            Face face = new Face(transform, positions, start, stride);
            // SBM 把网格四边形按 ABC、CDA 写成两个三角形。同一平面的两半要一起移动。
            if (mesh && start + 18 <= positions.length
                    && samePoint(positions, start, start + 15) && samePoint(positions, start + 6, start + 9)
                    && face.canJoin(positions, start + 12)) {
                stride = 18;
                face = new Face(transform, positions, start, stride);
            }
            if (face.area > 1e-10f) faces.add(face);
            start += stride;
        }
    }

    private static boolean samePoint(float[] p, int a, int b) {
        return p[a] == p[b] && p[a + 1] == p[b + 1] && p[a + 2] == p[b + 2];
    }

    private int separate(List<Face> faces) {
        if (faces.size() < 2) return 0;
        // 沿车长扫描包围盒，再在各自平面上做分离轴测试。只共边或共点不处理。
        faces.sort(Comparator.comparingDouble(f -> f.min.z));
        var affected = new ArrayList<Face>();
        var axis = new Vector3f();
        for (int i = 0; i < faces.size(); i++) {
            Face a = faces.get(i);
            for (int j = i + 1; j < faces.size(); j++) {
                Face b = faces.get(j);
                if (b.min.z > a.max.z + RANGE) break;
                if (b.min.x > a.max.x + RANGE || a.min.x > b.max.x + RANGE
                        || b.min.y > a.max.y + RANGE || a.min.y > b.max.y + RANGE) continue;
                if (Math.abs(a.normal.dot(b.normal)) < 0.999999f
                        || a.normal.cross(b.normal, axis).lengthSquared() > PARALLEL_EPS_SQUARED) continue;
                if (Math.abs(a.distance(b.points[0])) > RANGE || !a.overlaps(b, axis) || !b.overlaps(a, axis)) continue;
                if (a.nearby == null) affected.add(a);
                if (b.nearby == null) affected.add(b);
                a.add(b);
                b.add(a);
            }
        }

        // 大面优先作为底层，小装饰面向外错开。已存在的平行层也要避开。
        affected.sort(Comparator.comparingDouble(f -> -f.area));
        int moved = 0;
        for (Face f : affected) {
            if (f.blocked(0, PLANE_EPS)) {
                float offset = f.freeOffset();
                if (offset != 0) {
                    Vector3f delta = f.move(offset);
                    var shifts = offsets.computeIfAbsent(f.positions, p -> new Vector3f[p.length / 3]);
                    for (int i = f.start; i < f.start + f.stride; i += 3) shifts[i / 3] = delta;
                    moved++;
                }
            }
            f.placed = true;
        }
        return moved;
    }

    private static final class Face {
        final Matrix4f transform;
        final float[] positions;
        final int start, stride;
        final Vector3f[] points;
        final Vector3f min = new Vector3f(Float.POSITIVE_INFINITY);
        final Vector3f max = new Vector3f(Float.NEGATIVE_INFINITY);
        final Vector3f normal;
        final float area;
        List<Face> nearby;
        boolean placed;
        float shift;

        Face(Matrix4f transform, float[] positions, int start, int stride) {
            this.transform = transform;
            this.positions = positions;
            this.start = start;
            this.stride = stride;
            points = new Vector3f[stride == 9 ? 3 : 4];
            for (int i = 0; i < points.length; i++) {
                int p = start + (stride == 18 && i == 3 ? 12 : i * 3);
                Vector3f v = transform.transformPosition(new Vector3f(positions[p], positions[p + 1], positions[p + 2]));
                points[i] = v;
                min.min(v);
                max.max(v);
            }
            Vector3f diagonal = points[2].sub(points[0], new Vector3f());
            Vector3f across = points[1].sub(points[points.length - 1], new Vector3f());
            normal = across.cross(diagonal);
            area = normal.length();
            if (area > 0) normal.div(area);
        }

        boolean canJoin(float[] p, int i) {
            var d = transform.transformPosition(new Vector3f(p[i], p[i + 1], p[i + 2]));
            if (Math.abs(distance(d)) > EDGE_EPS) return false;
            var ac = points[2].sub(points[0], new Vector3f());
            return ac.cross(d.sub(points[0])).dot(normal) > 1e-10f;
        }

        float distance(Vector3f p) {
            Vector3f origin = points[0];
            return normal.x * (p.x - origin.x) + normal.y * (p.y - origin.y) + normal.z * (p.z - origin.z);
        }

        boolean overlaps(Face other, Vector3f axis) {
            // Derive the inside side from this polygon's centroid instead of assuming
            // the baked winding agrees with its normal. A duplicated back face may
            // deliberately use the opposite winding, while its projected footprint
            // is still the same.
            var center = new Vector3f();
            for (var point : points) center.add(point);
            center.div(points.length);
            Vector3f from = points[points.length - 1];
            for (Vector3f to : points) {
                normal.cross(to.sub(from, axis), axis);
                float edge = EDGE_EPS * axis.length();
                float centerSide = (center.x - from.x) * axis.x
                        + (center.y - from.y) * axis.y
                        + (center.z - from.z) * axis.z;
                if (Math.abs(centerSide) <= edge) {
                    from = to;
                    continue;
                }
                float sideSign = Math.signum(centerSide);
                boolean inside = false;
                for (Vector3f p : other.points) {
                    float side = (p.x - from.x) * axis.x + (p.y - from.y) * axis.y + (p.z - from.z) * axis.z;
                    if (side * sideSign > edge) {
                        inside = true;
                        break;
                    }
                }
                if (!inside) return false;
                from = to;
            }
            return true;
        }

        void add(Face face) {
            if (nearby == null) nearby = new ArrayList<>(2);
            nearby.add(face);
        }

        boolean blocked(float offset, float gap) {
            for (Face b : nearby) {
                if (offset == 0 && !b.placed) continue;
                float diff = distance(b.points[0]) + b.shift * normal.dot(b.normal) - offset;
                if (Math.abs(diff) < gap) return true;
            }
            return false;
        }

        // 先在外侧找空层。多层共面时只使用 0.004 的整数倍，不压缩间距。
        float freeOffset() {
            for (int sign = 1; sign >= -1; sign -= 2) {
                for (int layer = 1; layer <= MAX_LAYERS; layer++) {
                    float d = sign * layer * STEP;
                    if (!blocked(d, STEP * 0.95f)) return d;
                }
            }
            throw new IllegalStateException("No free surface layer within 0.064 model pixels");
        }

        Vector3f move(float offset) {
            shift = offset;
            // 绑定姿态仅有旋转和平移，转置旋转将法向偏移变回骨骼局部坐标。
            Vector3f delta = normal.mulTransposeDirection(transform, new Vector3f()).mul(offset);
            for (int i = start; i < start + stride; i += 3) {
                positions[i] += delta.x;
                positions[i + 1] += delta.y;
                positions[i + 2] += delta.z;
            }
            return delta;
        }
    }
}
