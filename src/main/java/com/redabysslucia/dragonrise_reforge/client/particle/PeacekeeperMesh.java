package com.redabysslucia.dragonrise_reforge.client.particle;

import com.redabysslucia.dragonrise_reforge.client.particle.FragmentMotion.Part;
import com.redabysslucia.dragonrise_reforge.client.particle.FragmentMotion.Slice;
import com.redabysslucia.dragonrise_reforge.client.particle.FractureMesh.Face;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/** 32x32 atlas shared by the animated player rig and all cut surfaces. UVs are in native pixels. */
public final class PeacekeeperMesh {
    public enum Style {
        CLASSIC(64), BLUE_HELMET(32), BARE(32), SLIM(64);

        public final int textureSize;

        Style(int textureSize) { this.textureSize = textureSize; }
    }
    private final List<Face> faces = new ArrayList<>();
    private final float x, y, z;

    private PeacekeeperMesh(Slice s, float ox, float oy) {
        x = ox - s.w() / 2f;
        y = oy - s.h() / 2f;
        z = -s.d() / 2f;
    }

    public static List<Face> whole(Part p, Style style) {
        return build(p, Slice.whole(p), 0, 0, style);
    }

    static List<Face> build(Part p, Slice s, float ox, float oy, Style style) {
        var mesh = new PeacekeeperMesh(s, ox, oy);
        switch (p) {
            case HEAD -> {
                mesh.exterior(p, s, 0, 0, 16, 0, 8, 8, 0, 24, 0, 24, 24, 0, 0);
                if (style == Style.BLUE_HELMET) mesh.helmet(s);
            }
            case BODY -> {
                mesh.exterior(p, s, 0, 8, 8, 8, 16, 16, 8, 16, 20, 16, 24, 0.17f, 0);
                mesh.pouch(s, 1, 5, 6, 4, 0.65f, 0, 8);
            }
            case LEFT_ARM, RIGHT_ARM -> {
                // The left shoulder bears the national flag, the right the UN patch.
                mesh.exterior(p, s, 20, 8, 20, 8, p == Part.RIGHT_ARM ? 28 : 20,
                        p == Part.LEFT_ARM ? 24 : 20, 8, 16, 28, 20, 28, 0, 0);
            }
            case LEFT_LEG, RIGHT_LEG -> mesh.exterior(p, s, 0, 20, 4, 20,
                    p == Part.RIGHT_LEG ? 8 : 12, p == Part.LEFT_LEG ? 8 : 12, 20, 24, 20, 28, 20, 0, 0);
            default -> { return List.of(); }
        }
        return List.copyOf(mesh.faces);
    }

    // The side and cap tiles are shared; the torso front and back stay independently paintable.
    private void exterior(Part part, Slice s, int fu, int fv, int bu, int bv, int lu, int ru, int sv,
                          int tu, int tv, int du, int dv, float depth, float width) {
        float l = x - (s.x() == 0 ? width : 0), r = x + s.w() + (s.x()+s.w() == part.width ? width : 0);
        float t = y, b = y + s.h(), f = z - (s.z() == 0 ? depth : 0), a = z + s.d() + (s.z()+s.d() == part.depth ? depth : 0);
        int back = part.width - s.x() - s.w(), left = part.depth - s.z() - s.d();
        if (s.z() == 0) front(l,t,f,r,b,fu+s.x(),fv+s.y(),s.w(),s.h());
        if (left == 0) back(l,t,a,r,b,bu+back,bv+s.y(),s.w(),s.h());
        if (s.x() == 0) side(l,t,f,a,b,false,lu+left,sv+s.y(),s.d(),s.h());
        if (back == 0) side(r,t,f,a,b,true,ru+s.z(),sv+s.y(),s.d(),s.h());
        if (s.y() == 0) cap(l,t,f,r,a,false,tu+s.x(),tv+left,s.w(),s.d());
        if (s.y()+s.h() == part.height) cap(l,b,f,r,a,true,du+s.x(),dv+left,s.w(),s.d());
    }

    private void helmet(Slice s) {
        if (s.y() != 0) return;
        boolean west = s.x() == 0, east = s.x()+s.w() == 8;
        boolean near = s.z() == 0, far = s.z()+s.d() == 8;
        float l = x - (west ? .48f : 0), r = x + s.w() + (east ? .48f : 0);
        float f = z - (near ? .56f : 0), a = z + s.d() + (far ? .48f : 0);
        float top = y - .55f, rim = y + 2.91f;
        int u = 8-s.x()-s.w(), v = 8-s.z()-s.d();
        cap(l,top,f,r,a,false,24+s.x(),v,s.w(),s.d());
        if (near) front(l,top,f,r,rim,s.x(),0,s.w(),3);
        if (far) back(l,top,a,r,rim,16+u,0,s.w(),3);
        if (west) side(l,top,f,a,rim,false,8+v,0,s.d(),3);
        if (east) side(r,top,f,a,rim,true,8+s.z(),0,s.d(),3);
        cap(l,rim,f,r,a,true,24+s.x(),v,s.w(),s.d());
    }

    private void pouch(Slice s, int px, int py, int w, int h, float depth, int u, int v) {
        int from = Math.max(py, s.y()), to = Math.min(py + h, s.y() + s.h());
        if (from >= to) return;
        float l = x+px, r = l+w, t = y+from-s.y(), b = y+to-s.y(), f = z-depth;
        front(l,t,f,r,b,u+px,v+from,w,to-from);
        side(l,t,f,z,b,false,u+px,v+from,1,to-from);
        side(r,t,f,z,b,true,u+px+w-1,v+from,1,to-from);
        if (from == py) cap(l,t,f,r,z,false,u+px,v+from,w,1);
        if (to == py+h) cap(l,b,f,r,z,true,u+px,v+to-1,w,1);
    }

    private void front(float l,float t,float f,float r,float b,int u,int v,int w,int h) {
        faces.add(new Face(new Vector3f(l,t,f), new Vector3f(r-l,0,0), new Vector3f(0,b-t,0),
                new Vector3f(0,0,-1), u,v,w,h,0));
    }

    private void back(float l,float t,float a,float r,float b,int u,int v,int w,int h) {
        faces.add(new Face(new Vector3f(r,t,a), new Vector3f(l-r,0,0), new Vector3f(0,b-t,0),
                new Vector3f(0,0,1), u,v,w,h,0));
    }

    private void side(float edge,float t,float f,float a,float b,boolean right,int u,int v,int w,int h) {
        faces.add(new Face(new Vector3f(edge,t,right?f:a), new Vector3f(0,0,right?a-f:f-a), new Vector3f(0,b-t,0),
                new Vector3f(right?1:-1,0,0), u,v,w,h,0));
    }

    private void cap(float l,float t,float f,float r,float a,boolean bottom,int u,int v,int w,int h) {
        faces.add(new Face(new Vector3f(l,t,a), new Vector3f(r-l,0,0), new Vector3f(0,0,f-a),
                new Vector3f(0,bottom?1:-1,0), u,v,w,h,0));
    }
}
