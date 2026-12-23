package pt.rotadiaria.app;

/**
 * Conservative odometer for road travel. Returns -1 for a discarded fix;
 * zero for a fresh segment; otherwise great-circle metres from the previous stored fix.
 * Never extrapolates through pauses, tunnels or service restarts.
 */
public final class GpsFilter {
    static final long MAX_GAP_MS=60_000L;
    static final double MAX_ACCURACY_M=45.0, MAX_SPEED_MPS=70.0;
    private long anchorTime=-1, recentTime=-1;
    private double anchorLat, anchorLon, anchorAcc, recentLat, recentLon, recentAcc;

    public void reset() { anchorTime=-1; recentTime=-1; }
    long lastPlausibleMs() { return recentTime; }

    /** timeMs is the monotonic capture time, not the wall clock or callback arrival time. */
    public double offer(long timeMs, double lat, double lon, double acc) {
        if (timeMs<0 || timeMs<=recentTime || !(lat>=-90 && lat<=90) ||
            !(lon>=-180 && lon<=180) || !(acc>0 && acc<=MAX_ACCURACY_M)) return -1;
        double delta=0;
        if (anchorTime>=0 && timeMs-recentTime<=MAX_GAP_MS) {
            double sinceRecent=distanceM(recentLat,recentLon,lat,lon);
            double maxJump=MAX_SPEED_MPS*((timeMs-recentTime)/1000d)+Math.max(acc,recentAcc);
            if (sinceRecent>maxJump) return -1;
            delta=distanceM(anchorLat,anchorLon,lat,lon);
            if (delta<Math.max(7,Math.hypot(anchorAcc,acc))) delta=-1;
        }
        recentTime=timeMs; recentLat=lat; recentLon=lon; recentAcc=acc;
        if (delta>=0) {
            anchorTime=timeMs; anchorLat=lat; anchorLon=lon; anchorAcc=acc;
        }
        return delta;
    }

    private static double distanceM(double lat1, double lon1, double lat2, double lon2) {
        double dy=Math.sin(Math.toRadians(lat2-lat1)*.5);
        double dx=Math.sin(Math.toRadians(lon2-lon1)*.5);
        double h=dy*dy+Math.cos(Math.toRadians(lat1))*Math.cos(Math.toRadians(lat2))*dx*dx;
        return 12_742_017.6 * Math.asin(Math.sqrt(Math.max(0, Math.min(1,h))));
    }
}
