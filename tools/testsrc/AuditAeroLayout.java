import io.ghx.vpn.ui.LayoutPolicy;
import io.ghx.vpn.ui.WallpaperPolicy;
import java.util.Arrays;
import java.util.Random;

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
        for (int n=-100;n<100;n++) check(WallpaperPolicy.blur(n)>=0 && WallpaperPolicy.blur(n)<=30,"blur clamp");
        rejected(0,10); rejected(-1,1); rejected(40001,1); rejected(20000,20000);
        for (int w : new int[]{1,32,480,1600,4000,12000,40000}) for (int h : new int[]{1,200,1200,3000}) {
            for (int edge : new int[]{480,1600}) {
                int sample=WallpaperPolicy.sample(w,h,edge);
                check((sample & (sample-1))==0,"power of two sampling");
                check(Math.max(w,h)/(double)sample<=edge,"bounded decode edge");
            }
        }
        Random random = new Random(23);
        for (int width : new int[]{1,2,7,23}) for(int height : new int[]{1,3,13}) for(int radius : new int[]{0,1,4,30}) {
            int[] data=new int[width*height];for(int i=0;i<data.length;i++)data[i]=0xff000000|random.nextInt(1<<24);
            int[] original=data.clone();WallpaperPolicy.soften(data,width,height,radius);
            if(radius==0)check(Arrays.equals(data,original),"zero blur unchanged");
            else {
                int[] reference=original.clone();
                for(int pass=0;pass<3;pass++){reference=slow(reference,width,height,radius,true);reference=slow(reference,width,height,radius,false);}
                check(Arrays.equals(data,reference),"separable blur matches reference");
            }
            Arrays.fill(data,0xffabc123);WallpaperPolicy.soften(data,width,height,radius);
            for(int pixel:data)check(pixel==0xffabc123,"solid color invariant");
        }
        System.out.println("AuditAeroLayout: "+checks+" checks passed; synthetic layout and bitmap math only");
    }
    static int[] slow(int[] in,int w,int h,int radius,boolean horizontal){
        int[] out=new int[in.length];for(int y=0;y<h;y++)for(int x=0;x<w;x++){
            int r=0,g=0,b=0;for(int k=-radius;k<=radius;k++){
                int px=horizontal?Math.max(0,Math.min(w-1,x+k)):x,py=horizontal?y:Math.max(0,Math.min(h-1,y+k));
                int c=in[py*w+px];r+=(c>>16)&255;g+=(c>>8)&255;b+=c&255;
            }int n=radius*2+1;out[y*w+x]=0xff000000|(r/n<<16)|(g/n<<8)|b/n;
        }return out;
    }
}
