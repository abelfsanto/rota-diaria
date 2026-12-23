package pt.rotadiaria.synthetic;
import android.app.*;
import android.content.*;
import android.os.*;
import android.view.accessibility.*;
import java.util.*;
public class Flow extends Instrumentation {
 StringBuilder checks=new StringBuilder(); UiAutomation ui;
 public void onCreate(Bundle b){super.onCreate(b); start();}
 AccessibilityNodeInfo find(String t) {
  AccessibilityNodeInfo r=ui.getRootInActiveWindow(); if(r==null)return null;
  ArrayDeque<AccessibilityNodeInfo> q=new ArrayDeque<>();q.add(r);
  while(!q.isEmpty()){AccessibilityNodeInfo n=q.removeFirst();CharSequence s=n.getText();
   if(s!=null && s.toString().equalsIgnoreCase(t))return n;
   for(int i=0;i<n.getChildCount();i++){AccessibilityNodeInfo c=n.getChild(i);if(c!=null)q.add(c);}
  }return null;
 }
 void pass(String t){checks.append("OK ").append(t).append("\n");Bundle b=new Bundle();b.putString("check",t);sendStatus(1,b);}
 void change(String t,boolean tap){
  long until=SystemClock.elapsedRealtime()+60000;
  while(SystemClock.elapsedRealtime()<until){AccessibilityNodeInfo n=find(t);if(n!=null){if(!tap||n.performAction(AccessibilityNodeInfo.ACTION_CLICK)){pass((tap?"Click: ":"Visible: ")+t);SystemClock.sleep(300);return;}}
   SystemClock.sleep(250);}
  throw new IllegalStateException("Missing or not clickable: "+t);
 }
 public void onStart(){Bundle b=new Bundle();try{ui=getUiAutomation();
  Intent i=new Intent();i.setClassName("pt.rotadiaria.app","pt.rotadiaria.app.MainActivity").setFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK);
  Activity a=startActivitySync(i);change("Iniciar turno",true);change("Iniciar viagem",true);change("Guardar",true);
  change("Ativar ou retomar GPS",false);change("Terminar viagem",true);change("Guardar",true);
  change("Terminar turno",true);change("Confirmar",true);change("Iniciar turno",false);
  change("Histórico",true);change("Viagens",false);change("Resumo",true);change("Agora",true);
  b.putString("result",checks.toString());finish(Activity.RESULT_OK,b);
 }catch(Throwable e){b.putString("error",e.toString());b.putString("partial",checks.toString());finish(Activity.RESULT_CANCELED,b);}}
}
