package pt.rotadiaria.synthetic;
import android.app.*;
import android.content.*;
import android.database.*;
import android.database.sqlite.*;
import android.os.*;
import android.service.notification.StatusBarNotification;
public final class GpsFlow extends Flow {
 int points(Context c){try(SQLiteDatabase db=SQLiteDatabase.openDatabase(c.getDatabasePath("rota_diaria.db").getPath(),null,SQLiteDatabase.OPEN_READONLY);
 Cursor k=db.rawQuery("SELECT COUNT(*) FROM points WHERE trip_id=(SELECT MAX(id) FROM trips)",null)){k.moveToFirst();return k.getInt(0);}}
 public void onStart(){Bundle b=new Bundle();try{ui=getUiAutomation();
  Intent i=new Intent(); i.setClassName("pt.rotadiaria.app","pt.rotadiaria.app.MainActivity").setFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK);
  Activity a=startActivitySync(i);change("Iniciar turno",true);change("Iniciar viagem",true);change("Guardar",true);
  change("Ativar ou retomar GPS",true);
  NotificationManager m=a.getSystemService(NotificationManager.class);
  long limit=SystemClock.elapsedRealtime()+40000;boolean active=false;
  while(SystemClock.elapsedRealtime()<limit && !active){for(StatusBarNotification n:m.getActiveNotifications()){if((n.getNotification().flags & Notification.FLAG_FOREGROUND_SERVICE)!=0){active=true;break;}}SystemClock.sleep(300);}
  if(!active)throw new AssertionError("Foreground service notification absent");pass("Android foreground-service notification present");
  limit=SystemClock.elapsedRealtime()+120000;while(points(a)<2 && SystemClock.elapsedRealtime()<limit)SystemClock.sleep(500);
  if(points(a)<2)throw new AssertionError("Two simulated GNSS fixes not recorded: "+points(a));pass("Emulator GPS provider persisted "+points(a)+" points in the real SQLite database");
  change("Terminar viagem",true);change("Guardar",true);change("Terminar turno",true);change("Confirmar",true);
  b.putString("result",checks.toString());finish(Activity.RESULT_OK,b);
 }catch(Throwable e){b.putString("error",e.toString());b.putString("partial",checks.toString());finish(Activity.RESULT_CANCELED,b);}}
}
