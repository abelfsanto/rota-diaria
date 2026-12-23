package pt.rotadiaria.app;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;

/**
 * Opt-in GPS session inside an already open trip. No boot receiver, background start,
 * network provider, battery exemptions or wake lock. GPS fixes are durably appended;
 * a user/app/system stop never closes the trip or invents its unobserved route.
 */
public final class TrackingService extends Service implements LocationListener {
    public static final String ACTION_START="pt.rotadiaria.app.START_GPS",
            ACTION_STOP="pt.rotadiaria.app.STOP_GPS",
            ACTION_STATUS="pt.rotadiaria.app.GPS_STATUS",
            EXTRA_TRIP_ID="tripId";
    private static final String PREF="gps_session", CHANNEL="gps_sessions";
    private static final int NOTICE=6819;
    private static final String READY="GPS desligado.",
            WAIT="À procura de sinal GPS…",
            SIGNAL="GPS com sinal · a guardar o percurso.",
            WEAK="Sem sinal GPS fiável. Não são estimados quilómetros.",
            INTERRUPTED="GPS interrompido. Retoma-o na app para continuar.";
    private static volatile boolean running=false;
    private static volatile String live=READY;
    private final GpsFilter filter=new GpsFilter();
    private final Handler timer=new Handler(Looper.getMainLooper());
    private LocationManager locations;
    private DriveStore store;
    private long boundTrip=0, startNs=0, lastValidMs=-1;
    private boolean foreground=false;
    private final Runnable watchdog=new Runnable() {
        @Override public void run() {
            if (!running) return;
            try {
                if (!checkSession()) return;
                long last=lastValidMs<0 ? startNs/1_000_000L : lastValidMs;
                if (SystemClock.elapsedRealtime()-last>GpsFilter.MAX_GAP_MS) {
                    filter.reset();
                    setLive(WEAK);
                }
            } catch (RuntimeException e) {
                finishGps("GPS parado: não foi possível verificar a viagem.");
                return;
            }
            timer.postDelayed(this,15_000L);
        }
    };
    public static boolean isTracking() { return running; }
    public static String status(Context context) {
        if (running) return live;
        SharedPreferences p=context.getSharedPreferences(PREF,MODE_PRIVATE);
        return p.getBoolean("wasRunning",false) ? INTERRUPTED : p.getString("message", READY);
    }
    private void ping() { sendBroadcast(new Intent(ACTION_STATUS).setPackage(getPackageName())); }
    private void setLive(String value) {
        if (value.equals(live)) return;
        live=value;
        if (foreground) {
            NotificationManager m=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);
            if(m!=null) m.notify(NOTICE,notice());
        }
        ping();
    }
    @Override public int onStartCommand(Intent intent,int flags,int startId) {
        String action=intent==null ? null : intent.getAction();
        if (!ACTION_START.equals(action)) {
            finishGps(ACTION_STOP.equals(action) ? "GPS em pausa." : INTERRUPTED);
            return START_NOT_STICKY;
        }
        try {
            if(checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED) {
                finishGps("Ativa a localização exata nas permissões para usar o GPS.");
                return START_NOT_STICKY;
            }
            if(store==null) store=new DriveStore(this);
            long id=store.activeTrip();
            if(id<=0 || intent.getLongExtra(EXTRA_TRIP_ID,id)!=id) {
                finishGps("GPS desligado: a viagem indicada não está aberta.");
                return START_NOT_STICKY;
            }
            if(running && boundTrip==id) return START_NOT_STICKY;
            if(running) releaseUpdates();
            boundTrip=id;
            locations=(LocationManager)getSystemService(LOCATION_SERVICE);
            if(locations==null || !locations.getAllProviders().contains(LocationManager.GPS_PROVIDER)) {
                finishGps("Este dispositivo não disponibiliza GPS.");
                return START_NOT_STICKY;
            }
            if(!locations.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                finishGps("Liga a localização do telemóvel e volta a iniciar o GPS.");
                return START_NOT_STICKY;
            }
            live=WAIT; ensureChannel();
            if(Build.VERSION.SDK_INT>=29)
                startForeground(NOTICE,notice(),ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION);
            else startForeground(NOTICE,notice());
            foreground=true;
            filter.reset();
            startNs=SystemClock.elapsedRealtimeNanos(); lastValidMs=-1;
            locations.requestLocationUpdates(LocationManager.GPS_PROVIDER,3000L,0f,this,Looper.getMainLooper());
            running=true;
            getSharedPreferences(PREF,MODE_PRIVATE).edit().putBoolean("wasRunning",true).apply();
            timer.removeCallbacks(watchdog); timer.postDelayed(watchdog,15_000L); ping();
        } catch(SecurityException e) {
            finishGps("GPS não autorizado. Abre a app e verifica a permissão de localização exata.");
        } catch(RuntimeException e) {
            finishGps("Não foi possível iniciar o GPS. Volta a tentar com a app aberta.");
        }
        return START_NOT_STICKY;
    }
    private boolean checkSession() {
        if(checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED) {
            finishGps("GPS parado: a permissão de localização exata foi retirada."); return false;
        }
        if(store==null || boundTrip<=0 || store.activeTrip()!=boundTrip) {
            finishGps("GPS desligado."); return false;
        }
        return true;
    }
    @Override public void onLocationChanged(Location fix) {
        if(!running || fix==null || !LocationManager.GPS_PROVIDER.equals(fix.getProvider())) return;
        try {
            if(!checkSession()) return;
            long ts=fix.getElapsedRealtimeNanos(), now=SystemClock.elapsedRealtimeNanos();
            if(ts<startNs || ts>now || now-ts>20_000_000_000L ||
                    fix.getTime()<=0 || !fix.hasAccuracy()) return;
            double m=filter.offer(ts/1_000_000L,fix.getLatitude(),fix.getLongitude(),fix.getAccuracy());
            if(filter.lastPlausibleMs()==ts/1_000_000L) {
                lastValidMs=ts/1_000_000L;
                setLive(SIGNAL);
            }
            if(m<0) return;
            store.addPoint(boundTrip,fix.getTime(),fix.getLatitude(),fix.getLongitude(),fix.getAccuracy(),m);
            ping();
        } catch(RuntimeException e) {
            finishGps("Registo GPS interrompido. Verifica a viagem e o espaço disponível.");
        }
    }
    @Override public void onProviderDisabled(String provider) {
        if(!running || !LocationManager.GPS_PROVIDER.equals(provider)) return;
        filter.reset(); lastValidMs=-1; setLive(WEAK);
    }
    @Override public void onProviderEnabled(String provider) {
        if(!running || !LocationManager.GPS_PROVIDER.equals(provider)) return;
        filter.reset(); lastValidMs=-1; startNs=SystemClock.elapsedRealtimeNanos(); setLive(WAIT);
    }
    @Override public void onStatusChanged(String provider,int status,Bundle extras) { /* Legacy hook. */ }
    private void ensureChannel() {
        if(Build.VERSION.SDK_INT>=26) {
            NotificationManager m=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);
            if(m!=null) m.createNotificationChannel(new NotificationChannel(CHANNEL,"Registo GPS",
                    NotificationManager.IMPORTANCE_LOW));
        }
    }
    @SuppressWarnings("deprecation") private Notification notice() {
        Notification.Builder b=Build.VERSION.SDK_INT>=26 ? new Notification.Builder(this,CHANNEL) :
                new Notification.Builder(this);
        int immutable=PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT;
        Intent launch=getPackageManager().getLaunchIntentForPackage(getPackageName());
        if(launch!=null) b.setContentIntent(PendingIntent.getActivity(this,1,launch,immutable));
        Intent pause=new Intent(this,TrackingService.class).setAction(ACTION_STOP);
        if(Build.VERSION.SDK_INT>=31) b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        return b.setSmallIcon(android.R.drawable.ic_menu_mylocation)
                .setContentTitle("Rota Diária · GPS").setContentText(live)
                .setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false)
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .addAction(android.R.drawable.ic_media_pause,"Pausar GPS",
                        PendingIntent.getService(this,2,pause,immutable)).build();
    }
    private void releaseUpdates() {
        timer.removeCallbacks(watchdog);
        if(locations!=null) {
            try { locations.removeUpdates(this); } catch(RuntimeException ignored) { /* permission revoked */ }
        }
        filter.reset(); lastValidMs=-1;
    }
    private void finishGps(String reason) {
        releaseUpdates(); running=false; live=reason; boundTrip=0;
        getSharedPreferences(PREF,MODE_PRIVATE).edit().putBoolean("wasRunning",false)
                .putString("message",reason).apply();
        if(foreground) { stopForeground(true); foreground=false; }
        ping(); stopSelf();
    }
    @Override public void onDestroy() {
        releaseUpdates();
        if(running) {
            running=false; live=INTERRUPTED;
            getSharedPreferences(PREF,MODE_PRIVATE).edit().putBoolean("wasRunning",false)
                    .putString("message",INTERRUPTED).apply();
            ping();
        }
        if(foreground) { stopForeground(true); foreground=false; }
        if(store!=null) { store.close(); store=null; }
        super.onDestroy();
    }
    @Override public IBinder onBind(Intent intent) { return null; }
}
