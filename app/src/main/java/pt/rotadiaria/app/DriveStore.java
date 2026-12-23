package pt.rotadiaria.app;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import java.util.ArrayList;
import java.util.List;

/** Registo privado da aplicação. Tempos em ms UTC, montantes em cêntimos e distâncias em metros. */
public final class DriveStore extends SQLiteOpenHelper {
    private static final String DB = "rota_diaria.db";
    private static final long MAX_CENTS = 999999999L;
    private static final double MAX_KM = 50000.0;

    public DriveStore(Context context) { super(context.getApplicationContext(), DB, null, 1); }
    @Override public void onConfigure(SQLiteDatabase db) {
        super.onConfigure(db);
        db.setForeignKeyConstraintsEnabled(true);
    }

    // SQL constante: os testes de persistência executam exatamente este esquema em SQLite.
    private static final String[] SCHEMA = {
        "CREATE TABLE shifts(id INTEGER PRIMARY KEY AUTOINCREMENT, start_ms INTEGER NOT NULL CHECK(start_ms>0), end_ms INTEGER NOT NULL DEFAULT 0 CHECK(end_ms=0 OR end_ms>=start_ms))",
        "CREATE UNIQUE INDEX one_open_shift ON shifts(end_ms) WHERE end_ms=0",
        "CREATE INDEX shifts_start ON shifts(start_ms)",
        "CREATE TABLE trips(id INTEGER PRIMARY KEY AUTOINCREMENT, shift_id INTEGER NOT NULL REFERENCES shifts(id) ON DELETE CASCADE, start_ms INTEGER NOT NULL CHECK(start_ms>0), end_ms INTEGER NOT NULL DEFAULT 0 CHECK(end_ms=0 OR end_ms>=start_ms), platform TEXT NOT NULL CHECK(length(platform) BETWEEN 1 AND 100), paid INTEGER NOT NULL CHECK(paid IN(0,1)), revenue INTEGER NOT NULL DEFAULT 0 CHECK(revenue BETWEEN 0 AND 999999999), costs INTEGER NOT NULL DEFAULT 0 CHECK(costs BETWEEN 0 AND 999999999), note TEXT NOT NULL DEFAULT '' CHECK(length(note)<=4000), meters REAL NOT NULL DEFAULT 0 CHECK(meters BETWEEN 0 AND 50000000), manual INTEGER NOT NULL DEFAULT 0 CHECK(manual IN(0,1)))",
        "CREATE UNIQUE INDEX one_open_trip ON trips(end_ms) WHERE end_ms=0",
        "CREATE INDEX trips_shift_start ON trips(shift_id,start_ms)",
        "CREATE TABLE points(trip_id INTEGER NOT NULL REFERENCES trips(id) ON DELETE CASCADE, stamp INTEGER NOT NULL CHECK(stamp>0), lat REAL NOT NULL CHECK(lat BETWEEN -90 AND 90), lon REAL NOT NULL CHECK(lon BETWEEN -180 AND 180), accuracy REAL NOT NULL CHECK(accuracy BETWEEN 0 AND 100000), step REAL NOT NULL CHECK(step BETWEEN 0 AND 50000000), PRIMARY KEY(trip_id,stamp))",
        "CREATE TRIGGER shifts_no_overlap BEFORE INSERT ON shifts WHEN EXISTS(SELECT 1 FROM shifts s WHERE (s.end_ms=0 OR NEW.start_ms<s.end_ms) AND (NEW.end_ms=0 OR s.start_ms<NEW.end_ms)) BEGIN SELECT RAISE(ABORT,'Já existe um turno nesse intervalo.'); END",
        "CREATE TRIGGER trips_in_shift BEFORE INSERT ON trips WHEN NOT EXISTS(SELECT 1 FROM shifts s WHERE s.id=NEW.shift_id AND s.start_ms<=NEW.start_ms AND (s.end_ms=0 OR (NEW.end_ms>0 AND NEW.end_ms<=s.end_ms))) BEGIN SELECT RAISE(ABORT,'O intervalo da viagem tem de estar dentro do turno.'); END",
        "CREATE TRIGGER trips_no_overlap BEFORE INSERT ON trips WHEN EXISTS(SELECT 1 FROM trips t WHERE t.shift_id=NEW.shift_id AND (t.end_ms=0 OR NEW.start_ms<t.end_ms) AND (NEW.end_ms=0 OR t.start_ms<NEW.end_ms)) BEGIN SELECT RAISE(ABORT,'Já existe uma viagem nesse intervalo.'); END",
        "CREATE TRIGGER shifts_close_guard BEFORE UPDATE OF end_ms ON shifts WHEN EXISTS(SELECT 1 FROM trips t WHERE t.shift_id=NEW.id AND (t.end_ms=0 OR t.end_ms>NEW.end_ms)) BEGIN SELECT RAISE(ABORT,'Termina as viagens antes de fechar o turno.'); END",
        "CREATE TRIGGER trips_close_guard BEFORE UPDATE OF end_ms ON trips WHEN EXISTS(SELECT 1 FROM points p WHERE p.trip_id=NEW.id AND p.stamp>NEW.end_ms) BEGIN SELECT RAISE(ABORT,'A hora final é anterior a um ponto do percurso.'); END",
        "CREATE TRIGGER points_active BEFORE INSERT ON points WHEN NOT EXISTS(SELECT 1 FROM trips t WHERE t.id=NEW.trip_id AND t.end_ms=0 AND t.start_ms<=NEW.stamp) BEGIN SELECT RAISE(ABORT,'A viagem não está ativa nesta hora.'); END",
        "CREATE TRIGGER points_add_distance AFTER INSERT ON points BEGIN UPDATE trips SET meters=meters+NEW.step WHERE id=NEW.trip_id; END",
        "CREATE TRIGGER shifts_guard_delete BEFORE DELETE ON shifts WHEN OLD.end_ms=0 BEGIN SELECT RAISE(ABORT,'Termina o turno antes de o apagar.'); END",
        "CREATE TRIGGER trips_guard_delete BEFORE DELETE ON trips WHEN OLD.end_ms=0 BEGIN SELECT RAISE(ABORT,'Termina a viagem antes de a apagar.'); END"
    };
    @Override public void onCreate(SQLiteDatabase db) { for (String ddl : SCHEMA) db.execSQL(ddl); }
    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        // Never replace a personal journal with an empty database during upgrade.
        throw new IllegalStateException("A migração desta versão da base de dados não está disponível.");
    }

    public static final class Shift {
        public final long id,start,end;
        private Shift(Cursor c) { id=c.getLong(0); start=c.getLong(1); end=c.getLong(2); }
    }
    public static final class Trip {
        public final long id,shiftId,start,end,revenueCents,costsCents;
        public final String platform,note;
        public final boolean paid,distanceManual;
        public final double meters;
        private Trip(Cursor c) {
            id=c.getLong(0); shiftId=c.getLong(1); start=c.getLong(2); end=c.getLong(3);
            platform=c.getString(4); paid=c.getInt(5)!=0; revenueCents=c.getLong(6);
            costsCents=c.getLong(7); note=c.getString(8); meters=c.getDouble(9); distanceManual=c.getInt(10)!=0;
        }
    }
    public static final class Point {
        public final long time;
        public final double lat,lon,accuracy,incrementalMeters;
        private Point(Cursor c) { time=c.getLong(0); lat=c.getDouble(1); lon=c.getDouble(2); accuracy=c.getDouble(3); incrementalMeters=c.getDouble(4); }
    }
    private static final String POINT_FIELDS="stamp,lat,lon,accuracy,step";
    private static final String TRIP_FIELDS="id,shift_id,start_ms,end_ms,platform,paid,revenue,costs,note,meters,manual";
    private static void positive(long n) { if(n<=0) throw new IllegalArgumentException("Identificador ou instante inválido."); }
    private static void range(double n,double lo,double hi,String error) { if(!(n>=lo && n<=hi)) throw new IllegalArgumentException(error); }
    private static void cents(long n) { if(n<0 || n>MAX_CENTS) throw new IllegalArgumentException("Montante fora do intervalo permitido."); }
    private static double meters(double km) { range(km,0,MAX_KM,"Distância fora do intervalo permitido."); return km*1000.0; }
    private static String platform(String value) {
        String s=value==null?"":value.trim();
        if(s.isEmpty()) s="Outra";
        if(s.length()>100 || s.indexOf('\0')!=-1) throw new IllegalArgumentException("Nome da plataforma inválido.");
        return s;
    }
    private static String note(String value) {
        if(value==null) return "";
        if(value.length()>4000 || value.indexOf('\0')!=-1) throw new IllegalArgumentException("A nota não pode ultrapassar 4 000 caracteres nem conter caracteres nulos.");
        return value;
    }
    private static String[] args(long id) { return new String[]{Long.toString(id)}; }
    private static long scalar(SQLiteDatabase db,String sql,String[] bind) {
        try(Cursor c=db.rawQuery(sql,bind)) { return c.moveToFirst()?c.getLong(0):0; }
    }
    private static void ensure(int rows,String error) { if(rows!=1) throw new IllegalStateException(error); }
    public long activeShift() { return scalar(getReadableDatabase(),"SELECT id FROM shifts WHERE end_ms=0",null); }
    public long activeTrip() { return scalar(getReadableDatabase(),"SELECT id FROM trips WHERE end_ms=0",null); }

    /** Double toque ao iniciar devolve o mesmo turno. */
    public long startShift(long now) {
        positive(now); SQLiteDatabase db=getWritableDatabase(); db.beginTransaction();
        try {
            long id=scalar(db,"SELECT id FROM shifts WHERE end_ms=0",null);
            if(id==0) { ContentValues v=new ContentValues(); v.put("start_ms",now); id=db.insertOrThrow("shifts",null,v); }
            db.setTransactionSuccessful(); return id;
        } finally { db.endTransaction(); }
    }
    public long addManualShift(long start,long end) {
        positive(start); if(end<=start) throw new IllegalArgumentException("O fim do turno tem de ser posterior ao início.");
        ContentValues v=new ContentValues(); v.put("start_ms",start); v.put("end_ms",end);
        return getWritableDatabase().insertOrThrow("shifts",null,v);
    }
    public void finishShift(long id,long now) {
        positive(id); positive(now); ContentValues v=new ContentValues(); v.put("end_ms",now);
        ensure(getWritableDatabase().update("shifts",v,"id=? AND end_ms=0 AND start_ms<=?",new String[]{""+id,""+now}),"Turno não ativo ou hora final anterior ao início.");
    }
    private static ContentValues baseTrip(long shiftId,long start,String origin,boolean paid) {
        positive(shiftId); positive(start); ContentValues v=new ContentValues(); v.put("shift_id",shiftId); v.put("start_ms",start);
        v.put("platform",platform(origin)); v.put("paid",paid?1:0); return v;
    }
    public long startTrip(long shiftId,long now,String platform,boolean paid) {
        ContentValues v=baseTrip(shiftId,now,platform,paid);
        return getWritableDatabase().insertOrThrow("trips",null,v);
    }
    private static void financial(ContentValues v,long revenue,long costs,String comment) {
        cents(revenue); cents(costs); v.put("revenue",revenue); v.put("costs",costs); v.put("note",note(comment));
    }
    public long addManualTrip(long shiftId,long start,long end,String platform,boolean paid,long revenueCents,long costsCents,String note,double kilometers) {
        if(end<=start) throw new IllegalArgumentException("O fim da viagem tem de ser posterior ao início.");
        ContentValues v=baseTrip(shiftId,start,platform,paid); financial(v,revenueCents,costsCents,note);
        v.put("end_ms",end); v.put("meters",meters(kilometers)); v.put("manual",1);
        return getWritableDatabase().insertOrThrow("trips",null,v);
    }
    public void finishTrip(long id,long now,long revenueCents,long costsCents,String note) {
        positive(id); positive(now); ContentValues v=new ContentValues(); financial(v,revenueCents,costsCents,note); v.put("end_ms",now);
        ensure(getWritableDatabase().update("trips",v,"id=? AND end_ms=0 AND start_ms<=?",new String[]{""+id,""+now}),"Viagem não ativa ou hora final anterior ao início.");
    }
    public void overrideDistance(long tripId,double km) {
        positive(tripId); ContentValues v=new ContentValues(); v.put("meters",meters(km)); v.put("manual",1);
        ensure(getWritableDatabase().update("trips",v,"id=? AND end_ms<>0",args(tripId)),"Só podes corrigir a distância de uma viagem terminada.");
    }

    /** Uma entrega GPS repetida, antiga ou já fora da gravação não altera o total. */
    public void addPoint(long tripId,long time,double lat,double lon,double accuracy,double incrementalMeters) {
        positive(tripId); positive(time);
        range(lat,-90,90,"Latitude inválida."); range(lon,-180,180,"Longitude inválida.");
        range(accuracy,0,100000,"Precisão inválida."); range(incrementalMeters,0,50000000,"Distância inválida.");
        SQLiteDatabase db=getWritableDatabase(); db.beginTransaction();
        try {
            long start=scalar(db,"SELECT start_ms FROM trips WHERE id=? AND end_ms=0",args(tripId));
            if(start!=0 && time>=start) {
                long last=scalar(db,"SELECT stamp FROM points WHERE trip_id=? ORDER BY stamp DESC LIMIT 1",args(tripId));
                if(time>last) {
                    ContentValues v=new ContentValues(); v.put("trip_id",tripId); v.put("stamp",time); v.put("lat",lat);
                    v.put("lon",lon); v.put("accuracy",accuracy); v.put("step",last==0?0.0:incrementalMeters);
                    db.insertOrThrow("points",null,v); // Trigger: ponto e incremento na mesma operação atómica.
                }
            }
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }
    /** A atualização periódica do ecrã ativo não precisa de materializar anos de histórico. */
    public Trip trip(long id) {
        if(id<=0) return null;
        try(Cursor c=getReadableDatabase().rawQuery("SELECT "+TRIP_FIELDS+" FROM trips WHERE id=?",args(id))) {
            return c.moveToFirst()?new Trip(c):null;
        }
    }
    public Shift shift(long id) {
        if(id<=0) return null;
        try(Cursor c=getReadableDatabase().rawQuery("SELECT id,start_ms,end_ms FROM shifts WHERE id=?",args(id))) {
            return c.moveToFirst()?new Shift(c):null;
        }
    }
    public List<Shift> shifts() {
        List<Shift> rows=new ArrayList<>();
        try(Cursor c=getReadableDatabase().rawQuery("SELECT id,start_ms,end_ms FROM shifts ORDER BY start_ms DESC,id DESC",null)) {
            while(c.moveToNext()) rows.add(new Shift(c));
        } return rows;
    }
    public List<Trip> trips() {
        List<Trip> rows=new ArrayList<>();
        try(Cursor c=getReadableDatabase().rawQuery("SELECT "+TRIP_FIELDS+" FROM trips ORDER BY start_ms DESC,id DESC",null)) {
            while(c.moveToNext()) rows.add(new Trip(c));
        } return rows;
    }
    public List<Point> points(long tripId) {
        positive(tripId); List<Point> rows=new ArrayList<>();
        try(Cursor c=getReadableDatabase().rawQuery("SELECT "+POINT_FIELDS+" FROM points WHERE trip_id=? ORDER BY stamp",args(tripId))) {
            while(c.moveToNext()) rows.add(new Point(c));
        } return rows;
    }
    public Point lastPoint(long tripId) {
        positive(tripId);
        try(Cursor c=getReadableDatabase().rawQuery("SELECT "+POINT_FIELDS+" FROM points WHERE trip_id=? ORDER BY stamp DESC LIMIT 1",args(tripId))) {
            return c.moveToFirst()?new Point(c):null;
        }
    }
    public void deleteTrip(long id) {
        positive(id); ensure(getWritableDatabase().delete("trips","id=? AND end_ms<>0",args(id)),"Viagem não encontrada ou ainda ativa.");
    }
    public void deleteShift(long id) {
        positive(id); ensure(getWritableDatabase().delete("shifts","id=? AND end_ms<>0",args(id)),"Turno não encontrado ou ainda ativo.");
    }
}
