import io.ghx.vpn.ui.LayoutPolicy;
import io.ghx.vpn.ui.WallpaperPolicy;

/** Synthetic policy/math tests; no app, image provider, network, core or VPN. */
public final class AuditAeroLayout {
    static int checks;
    static void check(boolean ok, String name) { checks++; if (!ok) throw new AssertionError(name); }
    static void rejected(int w, int h) { try { WallpaperPolicy.dimensions(w,h); throw new AssertionError("Dimensions accepted"); } catch (IllegalArgumentException expected) { checks++; } }
    public static void main(String[] args) {
        for (int width = 240; width <= 2200; width += 7) for (float scale : new float[]{1,1.3f,1.5f,2}) {
            int rail = LayoutPolicy.railWidth(width); check(rail >= 48 && rail <= 76, "compact touchable rail");
            int content = Math.min(LayoutPolicy.contentLimit(true), width - rail) - 24;
            for (int min : new int[]{160,300,310}) {
                int max = min == 160 ? 4 : 2;
                int columns = LayoutPolicy.columns(content, scale, min, max);
                check(columns >= 1 && columns <= max, "bounded columns");
                int cell = (content - (columns-1)*12) / columns;
                check(columns == 1 || cell >= Math.round(min * scale), "no squeezed wide-screen cards");
                check(columns <= LayoutPolicy.columns(content, 1, min, max), "font enlargement reduces columns");
            }
        }
        check(LayoutPolicy.columns(272,1,160,4)==1,"phone single proxy column");
        check(LayoutPolicy.columns(900,1,300,2)==2,"tablet dashboard two columns");
        check(LayoutPolicy.columns(1120,1,160,4)==4,"tablet proxy grid");
        for (int n=-100;n<=200;n++) {
            int t=WallpaperPolicy.transparency(n),a=WallpaperPolicy.imageAlpha(n);
            check(t>=0&&t<=100,"transparency clamp");check(a>=0&&a<=255,"alpha clamp");
            check(a==Math.round((100-t)*255f/100f),"percent to image alpha");
            if(n>-100)check(a<=WallpaperPolicy.imageAlpha(n-1),"monotonic image fade");
        }
        check(WallpaperPolicy.imageAlpha(Integer.MIN_VALUE)==255,"minimum clamps before arithmetic");
        check(WallpaperPolicy.imageAlpha(Integer.MAX_VALUE)==0,"maximum clamps before arithmetic");
        check(WallpaperPolicy.imageAlpha(0)==255&&WallpaperPolicy.imageAlpha(100)==0,"exact endpoints");
        rejected(0,10);rejected(-1,1);rejected(40001,1);rejected(20000,20000);
        for(int w:new int[]{1,32,480,1600,4000,12000,40000})for(int h:new int[]{1,200,1200,3000})for(int edge:new int[]{480,1600}) {
            int sample=WallpaperPolicy.sample(w,h,edge);
            check((sample & (sample-1))==0,"power of two sampling");
            check(Math.max(w,h)/(double)sample<=edge,"bounded decode edge");
        }
        System.out.println("AuditAeroLayout: "+checks+" checks passed; synthetic layout and transparency only");
    }
}
