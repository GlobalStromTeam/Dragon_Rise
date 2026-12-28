package com.redabysslucia.dragonrise_reforge.client.particle;

import com.redabysslucia.dragonrise_reforge.client.particle.FragmentMotion.Part;
import com.redabysslucia.dragonrise_reforge.client.particle.FragmentMotion.Injury;
import com.redabysslucia.dragonrise_reforge.client.particle.FragmentMotion.Slice;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Model-space pixels, +Y down, -Z toward the face. Only exterior faces sample the original skin. */
public final class FractureMesh {
    public record Face(Vector3f origin, Vector3f across, Vector3f down, Vector3f normal,
                       int u, int v, int width, int height, int color) {}

    public record Section(Part part, List<Face> skin, List<Face> tissue, Vector3f pivot) {
        // Keep the back of the larger head level with the floor as the torso lands.
        public float lift(float progress, float direction) {
            return part == Part.HEAD ? 2.25f * progress * direction : 0;
        }

        public Quaternionf joint(float progress, float direction) {
            boolean arm = part == Part.LEFT_ARM || part == Part.RIGHT_ARM;
            float spread = switch (part) {
                case LEFT_ARM -> -0.73f;
                case RIGHT_ARM -> 0.49f;
                case LEFT_LEG -> -0.11f;
                case RIGHT_LEG -> 0.19f;
                default -> 0;
            };
            float lift = arm ? 0.32f * direction * (float) Math.sin(progress * Math.PI) : 0;
            return new Quaternionf().rotationZ(spread * progress).rotateX(lift);
        }
    }

    private record Key(Part part, Slice slice, Injury injury, PeacekeeperMesh.Style style) {}
    private static final Map<Key, List<Section>> CACHE = new ConcurrentHashMap<>();
    private final List<Face> skin = new ArrayList<>(), tissue = new ArrayList<>();
    private final float ox, oy;
    private final boolean slimArm;

    public static List<Section> of(FragmentMotion piece) {
        return of(piece, PeacekeeperMesh.Style.CLASSIC);
    }

    public static List<Section> of(FragmentMotion piece, PeacekeeperMesh.Style style) {
        return CACHE.computeIfAbsent(new Key(piece.part, piece.slice, piece.injury, style), key -> {
            if (key.part != Part.CORPSE) return List.of(section(key.part, key.slice, Injury.SHATTER, style));
            var body = new ArrayList<Section>(6);
            for (Part part : List.of(Part.BODY, Part.RIGHT_ARM, Part.LEFT_ARM, Part.RIGHT_LEG, Part.LEFT_LEG, Part.HEAD)) {
                if (part == Part.HEAD && key.injury == Injury.HEADSHOT) continue;
                Slice slice = part == key.injury.limb ? new Slice(0, 0, 0, 4, key.injury.cut, 4) : Slice.whole(part);
                body.add(section(part, slice, key.injury, style));
            }
            return List.copyOf(body);
        });
    }

    private FractureMesh(float ox, float oy, boolean slimArm) {
        this.ox = ox;
        this.oy = oy;
        this.slimArm = slimArm;
    }

    private static Section section(Part p, Slice s, Injury injury, PeacekeeperMesh.Style style) {
        boolean attached = injury != Injury.SHATTER;
        int center = injury == Injury.HEADSHOT ? 12 : 16;
        boolean arm = p == Part.LEFT_ARM || p == Part.RIGHT_ARM;
        boolean slimArm = arm && style == PeacekeeperMesh.Style.SLIM;
        // The narrow player rig places shoulders half a pixel lower and closer to the torso.
        float origin = (float) (center - p.y) + (slimArm ? 0.5f : 0);
        float x = slimArm ? Math.copySign(5.5f, (float) p.x) : (float) p.x;
        var mesh = new FractureMesh(attached ? x : 0, attached ? origin + (s.h() - p.height) * 0.5f : 0, slimArm);
        if (style.textureSize == 32 && !p.chip()) {
            mesh.skin.addAll(PeacekeeperMesh.build(p, s, mesh.ox, mesh.oy, style));
        } else switch (p) {
            case HEAD -> mesh.layers(p, s, 0, 0, 32, 0);
            case BODY -> mesh.layers(p, s, 16, 16, 16, 32);
            case RIGHT_ARM -> mesh.layers(p, s, 40, 16, 40, 32);
            case LEFT_ARM -> mesh.layers(p, s, 32, 48, 48, 48);
            case RIGHT_LEG -> mesh.layers(p, s, 0, 16, 0, 32);
            case LEFT_LEG -> mesh.layers(p, s, 16, 48, 0, 48);
            case BLOOD, BONE -> mesh.box(0, 0, 0, 1, s.h(), 1, 0xffffff);
        }
        if (p == Part.BODY) {
            mesh.torso(s, attached, injury == Injury.HEADSHOT);
        } else if (p.organ()) {
            mesh.organs(p);
        } else if (p == Part.HEAD) {
            if (injury == Injury.HEADSHOT_REAR && style == PeacekeeperMesh.Style.CLASSIC) mesh.rearWound();
            else if (!attached) {
                if (s.w() == 8) mesh.stump(0, 4, 1, 3);
                else mesh.skull(s);
            }
        } else if (!p.chip()) {
            if (!attached) mesh.stump(0, -s.h() / 2f, -1, p.ordinal());
            if (s.y() + s.h() < p.height) mesh.stump(0, s.h() / 2f, 1, p.ordinal() + 1);
        }
        var pivot = new Vector3f(mesh.ox, attached ? origin - (arm ? 4 : 6) : 0, 0);
        return new Section(p, List.copyOf(mesh.skin), List.copyOf(mesh.tissue), pivot);
    }

    private void torso(Slice s, boolean attached, boolean headless) {
        float half = s.h() / 2f;
        if (s.y() == 0) {
            if (!attached || headless) stump(0, -half, -1, 0);
            if (!attached) {
                for (int sign : new int[]{-1, 1}) {
                    box(sign * 4.2f, -half + 2.2f, 0, 0.8f, 3.6f, 3.6f, 0x761421);
                    box(sign * 4.7f, -half + 2, 0.2f, 1.1f, 1.4f, 1.3f, 0xd8b99a);
                }
            }
        }
        if (!attached && s.y() + s.h() == Part.BODY.height) {
            stump(-2, half, 1, 1);
            stump(2, half, 1, 2);
        }
        if (s.h() == Part.BODY.height) return;
        int sign = s.y() == 0 ? 1 : -1;
        float edge = sign * half;
        box(0, edge + sign * 0.16f, 0, 8, 0.54f, 4, 0x530e1a);
        box(-1.57f, edge + sign * 0.5f, -0.37f, 3.76f, 1.02f, 2.61f, 0x821c27);
        box(1.53f, edge + sign * 0.73f, -0.65f, 2.35f, 1.45f, 2.15f, 0x9e2830);
        box(-3.28f, edge + sign * 0.79f, -1.12f, 0.89f, 1.51f, 1.32f, 0xb33639);
        // Vertebrae at the rear, with short projections on either side of the spine.
        box(0, edge + sign * 1.05f, 1.11f, 1.08f, 2.1f, 1.09f, 0xb88774);
        box(0, edge + sign * 1.82f, 1.1f, 1.52f, 0.62f, 1.41f, 0xe9cba9);
        for (int side : new int[]{-1, 1}) {
            box(side * 1.56f, edge + sign * 0.55f, 1.13f, 2.14f, 0.62f, 0.81f, 0xd3a888);
            box(side * 2.87f, edge + sign * 0.8f, 0.59f, 0.81f, 0.81f, 1.45f, 0xe2c2a4);
        }
        if (sign < 0) {
            box(-1.37f, edge - 1.14f, -0.8f, 2.76f, 0.93f, 1.08f, 0xb54046);
            box(-0.32f, edge - 1.56f, -0.69f, 0.95f, 1.26f, 1.12f, 0x922932);
        }
    }

    private void organs(Part part) {
        switch (part) {
            case HEART -> {
                box(0, 0.01f, 0, 1.93f, 1.72f, 1.91f, 0x841527);
                box(-0.32f, 0.94f, 0, 1.15f, 1.04f, 1.42f, 0x611222);
                box(-0.48f, -0.69f, -0.38f, 0.98f, 0.76f, 1.28f, 0xba3741);
                box(0.32f, -1.01f, 0.18f, 0.78f, 0.98f, 0.74f, 0xa74744);
                box(0.64f, -0.22f, -0.87f, 0.48f, 1.07f, 0.34f, 0x531528);
            }
            case LIVER -> {
                box(-0.65f, 0, 0, 2.68f, 1.9f, 2.91f, 0x60152b);
                box(1.08f, -0.12f, 0.23f, 1.82f, 1.31f, 2.25f, 0x732035);
                box(-0.37f, -0.86f, -0.3f, 1.96f, 0.43f, 1.67f, 0x923043);
                box(-1.22f, 0.07f, -1.41f, 1.17f, 1.15f, 0.31f, 0x8c2734);
            }
            case INTESTINES -> {
                // Folded lengths with alternating bends and a loose end.
                for (int i = 0; i < 3; i++) {
                    float y = i - 1;
                    box(0.1f, y, 0.26f, 3.56f, 0.97f, 1.73f, i == 1 ? 0x8d2838 : 0xb1484c);
                    box(-0.24f, y + 0.02f, -0.76f, 2.76f, 0.87f, 1.19f, i == 1 ? 0xa43942 : 0xc05a54);
                }
                box(-1.83f, -0.47f, -0.1f, 1.08f, 1.97f, 2.24f, 0x932c3b);
                box(1.76f, 0.48f, -0.31f, 1.28f, 1.88f, 2.27f, 0xa63a44);
                box(-1.81f, 1, -0.54f, 1.38f, 0.87f, 1.08f, 0x872735);
            }
        }
    }

    private void layers(Part p, Slice s, int u, int v, int overlayU, int overlayV) {
        exterior(p, s, u, v, 0);
        exterior(p, s, overlayU, overlayV, p == Part.HEAD ? 0.5f : 0.25f);
    }

    private void exterior(Part p, Slice s, int u, int v, float inflate) {
        // Expand only at original edges. The two sides of a cut must meet at the same plane.
        int x = s.x(), y = s.y(), z = s.z(), w = s.w(), h = s.h(), d = s.d();
        int W = p.width, H = p.height, D = p.depth;
        // Arm cuts always span the whole cross-section. Both layers use three-pixel UV strips.
        if (slimArm) W = w = 3;
        float l = -w / 2f - (x == 0 ? inflate : 0), r = w / 2f + (x + w == W ? inflate : 0);
        float t = -h / 2f - (y == 0 ? inflate : 0), b = h / 2f + (y + h == H ? inflate : 0);
        float f = -d / 2f - (z == 0 ? inflate : 0), a = d / 2f + (z + d == D ? inflate : 0);
        if (z == 0) face(l,t,f, r-l,0,0, 0,b-t,0, 0,0,-1, u+D+x,v+D+y,w,h,0);
        if (z+d == D) face(r,t,a, l-r,0,0, 0,b-t,0, 0,0,1, u+2*D+2*W-x-w,v+D+y,w,h,0);
        if (x == 0) face(l,t,a, 0,0,f-a, 0,b-t,0, -1,0,0, u+D-z-d,v+D+y,d,h,0);
        if (x+w == W) face(r,t,f, 0,0,a-f, 0,b-t,0, 1,0,0, u+D+W+z,v+D+y,d,h,0);
        if (y == 0) face(l,t,a, r-l,0,0, 0,0,f-a, 0,-1,0, u+D+x,v+D-z-d,w,d,0);
        if (y+h == H) face(l,b,a, r-l,0,0, 0,0,f-a, 0,1,0, u+D+W+x,v+D-z-d,w,d,0);
    }

    // Recess only interior pixels of both rear UV layers. Keep the original atlas and outer contour.
    private void rearWound() {
        skin.removeIf(f -> f.normal.z == 1);
        String[] mask = {"........", "........", "...hr...", "..rdd...",
                         "..cdrr..", ".rr.....", "........", "........"};
        for (int y = 0; y < 8; y++) {
            String row = mask[y];
            for (int x = 0; x < 8;) {
                char cell = row.charAt(x);
                if (cell == '.') {
                    int start = x++;
                    while (x < 8 && row.charAt(x) == '.') x++;
                    for (int layer = 0; layer < 2; layer++) {
                        float step = 1 + layer / 8f, rear = 4 + layer * .5f;
                        face(rear - start*step, y*step - rear, rear, (start-x)*step,0,0, 0,step,0,
                                0,0,1, 24 + layer*32 + start,8+y,x-start,1,0);
                    }
                } else {
                    // Keep the original skin pixels as the lining behind the irregular inset.
                    for (int layer = 0; layer < 2; layer++) {
                        float step = 1 + layer / 8f, rear = 4 + layer * .5f;
                        face(rear - x*step, y*step - rear, 2.9f + layer*.04f, -step,0,0, 0,step,0,
                                0,0,1, 24 + layer*32 + x,8+y,1,1,0);
                    }
                    // Dark inset and a stepped rim close the opening without protruding through the outer layer.
                    float depth = cell == 'd' ? 3.05f : cell == 'c' ? 3.5f : 4.06f;
                    int shade = switch (cell) {
                        case 'd' -> 0x490e19;
                        case 'c' -> 0x801823;
                        case 'h' -> 0xb43a38;
                        default -> 0x91212b;
                    };
                    box(3.5f-x, y-3.5f, (depth+3)/2, 1,1,depth-3,shade);
                    x++;
                }
            }
        }
    }

    // A torn rim, two asymmetric strips of muscle, a recessed marrow line and a chipped bone tip.
    private void stump(float x, float y, int sign, int variant) {
        int side = (variant & 1) == 0 ? 1 : -1;
        float tip = (variant & 2) == 0 ? 1.7f : 2.3f;
        box(x, y + sign * 0.22f, 0, 4, 0.62f, 4, 0x61101c);
        box(x - side * 1.28f, y + sign * 0.54f, -0.35f, 1.25f, 1.04f, 2.86f, 0xa1272c);
        box(x + side * 0.64f, y + sign * 0.34f, 1.32f, 2.37f, 0.82f, 1.17f, 0x881927);
        box(x + side * 1.42f, y + sign * 0.68f, -1.12f, 0.82f, 1.25f, 1.22f, 0xc1423a);
        box(x + side * 0.15f, y + sign * tip / 2, -0.14f, 1.24f, tip, 1.28f, 0xcbaa8e);
        box(x + side * 0.31f, y + sign * tip, -0.25f, 0.91f, 0.69f, 1.01f, 0xefd8b4);
        box(x - side * 0.19f, y + sign * (tip + 0.04f), -0.42f, 0.37f, 0.26f, 0.45f, 0x8c483a);
    }

    private void skull(Slice s) {
        int x = s.x() == 0 ? 1 : -1, y = s.y() == 0 ? 1 : -1, z = s.z() == 0 ? 1 : -1;
        // The inner core closes all three cut planes. Offset the bone rim toward the outer skin.
        box(x * 0.12f, y * 0.12f, z * 0.12f, 3.98f, 3.98f, 3.98f, 0x701121);
        box(x * 2.12f, -y * 1.18f, -z * 0.3f, 0.46f, 0.85f, 2.92f, 0xe0c4a3);
        box(-x * 0.54f, y * 2.1f, -z * 1.25f, 2.56f, 0.59f, 0.83f, 0xc7a488);
        box(-x * 1.24f, -y * 0.28f, z * 2.08f, 0.87f, 2.68f, 0.7f, 0xd7b597);
        box(x * 1.62f, y * 1.47f, z * 1.67f, 1.79f, 2.17f, 1.62f, 0xaa3037);
        box(x * 0.13f, y * 2.07f, z * 0.19f, 1.15f, 0.84f, 1.04f, 0xc44442);
    }

    private void box(float x, float y, float z, float w, float h, float d, int color) {
        float l = x - w/2, r = x + w/2, t = y - h/2, b = y + h/2, f = z - d/2, a = z + d/2;
        face(l,t,f, w,0,0, 0,h,0, 0,0,-1, 0,0,1,1,color);
        face(r,t,a, -w,0,0, 0,h,0, 0,0,1, 0,0,1,1,color);
        face(l,t,a, 0,0,-d, 0,h,0, -1,0,0, 0,0,1,1,color);
        face(r,t,f, 0,0,d, 0,h,0, 1,0,0, 0,0,1,1,color);
        face(l,t,a, w,0,0, 0,0,-d, 0,-1,0, 0,0,1,1,color);
        face(l,b,a, w,0,0, 0,0,-d, 0,1,0, 0,0,1,1,color);
    }

    private void face(float x, float y, float z, float ux, float uy, float uz, float vx, float vy, float vz,
                      int nx, int ny, int nz, int u, int v, int w, int h, int color) {
        if (slimArm && color != 0) {
            x *= 0.75f;
            ux *= 0.75f;
            vx *= 0.75f;
        }
        (color == 0 ? skin : tissue).add(new Face(new Vector3f(x + ox, y + oy, z),
                new Vector3f(ux, uy, uz), new Vector3f(vx, vy, vz), new Vector3f(nx, ny, nz), u, v, w, h, color));
    }
}
