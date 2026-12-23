package pt.rotadiaria.app;

/* JVM-only deterministic trips. No Android device, map or service required. */
public final class GpsFilterTest {
    private static int cases;
    private static final double LAT=37.95, LON=-8.86;
    private static final long T=100000;
    private static void yes(boolean condition, String label) {
        if (!condition) throw new AssertionError(label);
        System.out.println("OK "+label);
        cases++;
    }
    private static boolean near(double value, double wanted, double radius) {
        return Math.abs(wanted-value)<=radius;
    }
    public static void main(String[] args) {
        GpsFilter f=new GpsFilter();
        yes(f.offer(T,LAT,LON,5)==0, "first observed fix starts a zero-metre segment");
        yes(f.offer(T+1000,LAT+.00003,LON,5)<0, "stationary wobble rejected");
        yes(near(f.offer(T+5000,LAT+.0009,LON,5),100,1), "movement measured from last stored anchor");
        yes(f.offer(T+10000,LAT+.0018,LON,110)<0, "inaccurate fix ignored");
        yes(f.offer(T+11000,LAT+1,LON,5)<0, "impossible speed ignored");
        yes(near(f.offer(T+15000,LAT+.0027,LON,5),200,1), "ordinary fix still works after outliers");
        yes(f.offer(T+10000,LAT+.001,LON,5)<0, "out-of-order fix ignored");
        yes(f.offer(T+15000,LAT+.0028,LON,5)<0, "duplicate timestamp ignored");
        yes(f.offer(T+90000,LAT+.1,LON,5)==0, "long reception gap not counted");
        yes(near(f.offer(T+95000,LAT+.1009,LON,5),100,1), "distance restarts after reception gap");
        f.reset();
        yes(f.offer(T+96000,LAT,LON,5)==0, "explicit pause or restart cannot bridge segments");
        int saved=0;
        for(int i=1;i<=200;i++) if(f.offer(T+96000+i*1000,LAT+.000025*Math.cos(i),LON,8)>=0)saved++;
        yes(saved==0, "stationary fixes over minutes do not accumulate drift");
        yes(near(f.offer(T+300000,LAT+.0003,LON,7),33,1), "long stationary stop is not a GPS gap");
        f.reset();
        yes(f.offer(T,Double.NaN,LON,5)<0 && f.offer(T,LAT,181,4)<0
            && f.offer(T,91,LON,4)<0 && f.offer(T,LAT,LON,0)<0
            && f.offer(T,LAT,LON,Double.POSITIVE_INFINITY)<0, "invalid measurements rejected");
        yes(f.offer(T,0,179.9999,3)==0 && near(f.offer(T+2000,0,-179.9999,3),22,1), "crossing the date line does not introduce a spike");
        f.reset(); f.offer(T,LAT,LON,4);
        for(int i=1;i<=6;i++) f.offer(T+5000*i,LAT,LON,4);
        yes(f.offer(T+31000,LAT+.004,LON,5)<0, "teleport immediately after long stop rejected");
        System.out.println("PASS: "+cases+" GPS cases.");
    }
}
